# Ændringer i backenden

Samlet liste over alt, appen har brug for, eller som bør rettes i backenden på `nav.blitzen.dk`.
Listen holdes opdateret for hvert trin i appen. Backenden opdateres af Antigravity.

Backenden ligger på Unraid under `/mnt/user/appdata/overvaag-nav/` (FastAPI i `api/`, eksponeret via
Nginx Proxy Manager, Proxy Host #30). Appen kalder kun `https://nav.blitzen.dk/`.

## Overblik

| ID | Hvad | Prioritet | Kræves af appen fra | Status |
|---|---|---|---|---|
| [B1](#b1-adressesøgning-get-apiv1geocode) | Nyt endpoint til adressesøgning | **Påkrævet** | Trin 1.6 | Åben |
| [B2](#b2-luk-metrics-og-events-for-internettet) | Luk `/metrics`, `/api/v1/metrics_internal` og `/api/v1/events` for internettet | **Sikkerhed, høj** | – | Åben |
| [B3](#b3-admin-token-kun-i-header-og-admin-kun-fra-lan) | Admin-token kun i header og admin kun fra LAN | Sikkerhed, mellem | – | Åben |
| [B4](#b4-device_uuid-i-adgangslogs) | `device_uuid` i proxyens adgangslogs | Privatliv, mellem | – | Åben |
| [B5](#b5-photo_url-som-null-i-stedet-for-tom-streng) | `photo_url: null` i stedet for `""` | Lav | – | Åben |
| [B6](#b6-svarskemaer-i-openapi) | Svarskemaer (`response_model`) i OpenAPI | Lav | – | Åben |
| [B7](#b7-rate-limiting-på-skrivende-endpoints) | Rate limiting på indberetning og stemmer | Mellem | – | Åben |
| [B8](#b8-rutevejledning-på-brugerens-sprog) | Rutevejledning på brugerens sprog (`language` → Valhalla) | Mellem | Trin 1.6 | Åben |
| [B9](#b9-store-fotos-gennem-proxyen) | Tillad fotos på op til ca. 20 MB gennem Nginx Proxy Manager | **Påkrævet (tjek)** | Trin 1.7 | Åben |

Appen virker med backenden, som den er i dag, bortset fra adressesøgning (B1). Alle andre punkter er
forbedringer, og appen håndterer allerede begge varianter, hvor det er relevant.

---

## B1: Adressesøgning (`GET /api/v1/geocode`)

**Påkrævet før trin 1.6.** Uden endpointet viser appen "søgning ikke tilgængelig", og brugeren kan kun
vælge destination på kortet, med koordinater eller fra favoritter.

Fuld kontrakt, færdig kode og installationsvejledning: [`docs/backend/geocode.md`](backend/geocode.md)
og [`docs/backend/geocode.py`](backend/geocode.py).

Kort fortalt:
1. Kopiér `geocode.py` til `api/`, tilføj `httpx` til requirements.
2. `app.include_router(geocode_router)` i FastAPI-appen. Genstart `overvaag_api`.

**Accepttest:**
```bash
curl -s "https://nav.blitzen.dk/api/v1/geocode?q=Vesterbrogade%201%20K%C3%B8benhavn" | jq '.[0]'
# Forventet: objekt med label, street, housenumber, postcode, city, latitude, longitude
curl -s -o /dev/null -w "%{http_code}\n" "https://nav.blitzen.dk/api/v1/geocode?q=ab"
# Forventet: 422 (under 3 tegn)
```

## B2: Luk metrics og events for internettet

OpenAPI-spec'en viser `/metrics`, `/api/v1/metrics_internal` og `/api/v1/events` uden krav om token.
Bag proxyen er de derfor sandsynligvis offentlige. `/api/v1/events` er en audit-log og kan indeholde
`device_uuid` og handlinger, og det ville gå imod appens løfte om privatliv.

**Rettelse** (enten/eller):
- **I Nginx Proxy Manager** (Proxy Host #30 → *Custom locations* eller *Advanced*):
  ```nginx
  location ~ ^/(metrics|api/v1/metrics_internal|api/v1/events) {
      allow 172.16.0.0/12;
      allow 192.168.0.0/16;
      allow 10.0.0.0/8;
      deny all;
      proxy_pass http://172.16.10.49:8088;
  }
  ```
- **Eller i FastAPI:** kræv `x-admin-token` på `/api/v1/events`, og flyt metrics til en port, der
  ikke er proxyet.

Prometheus/VictoriaMetrics kan stadig skrabe direkte på `http://172.16.10.49:8088/metrics` fra LAN.

**Accepttest** (fra en maskine uden for LAN, fx mobildata):
```bash
for p in metrics api/v1/metrics_internal api/v1/events; do
  curl -s -o /dev/null -w "$p %{http_code}\n" "https://nav.blitzen.dk/$p"
done
# Forventet: 403 (eller 401) for alle tre
```

## B3: Admin-token kun i header og admin kun fra LAN

Admin-endpoints tager imod token både som header `x-admin-token` og som query `?token=`. En token i
URL'en ender i proxyens adgangslogs, i browserhistorik og i Referer-headers.

**Rettelse:**
1. Fjern `token` som query-parameter i FastAPI, og accepter kun `x-admin-token`.
   Opdatér web-admin-panelet (`/admin/`) til at sende headeren.
2. Anbefalet: begræns `/admin/` og `/api/v1/admin/` til LAN/VPN i NPM med samme `allow`/`deny` som i B2.
   Appen bruger ingen admin-endpoints.

**Accepttest:**
```bash
curl -s -o /dev/null -w "%{http_code}\n" "https://nav.blitzen.dk/api/v1/admin/devices?token=$ADMIN_TOKEN"
# Forventet: 401/403 (query-token afvises)
```

## B4: `device_uuid` i adgangslogs

Appen sender `device_uuid` som query-parameter på GET-kald, fordi API'et kræver det (fx
`/api/v1/points?...&device_uuid=…`). Nginx logger hele URL'en, så adgangsloggen kobler IP-adresse og
`device_uuid` sammen.

**Rettelse** (vælg én):
- **Hurtigst:** slå adgangslog fra for `/api/` i NPM (`access_log off;` i en custom location), eller
  brug et logformat uden query-string.
- **På sigt:** lad backenden også acceptere headeren `X-Device-UUID` på alle endpoints. Sig til, når
  det er på plads, så skifter appen over (en lille ændring i `OvervaagNavApi.kt`).

## B5: `photo_url` som `null` i stedet for tom streng

Produktions-API'et returnerer `"photo_url": ""` for punkter uden foto. Appen behandler `""` og `null`
ens, så det er kun kosmetisk, men `null` er mere korrekt. Relative stier (`/uploads/x.jpg`) og
absolutte URL'er virker begge i appen.

## B6: Svarskemaer i OpenAPI

Alle svar står som "Successful Response" med tomt skema. Tilføj `response_model=` på endpoints, så
`/docs` beskriver formaterne, og ændringer kan opdages. Særligt uklare i dag:
- `POST /api/v1/points` (201): hvad returneres? Appen ignorerer i dag svaret.
- `POST /api/v1/favorites` (201): returneres det nye `id`? Appen henter listen igen efter oprettelse.
- `GET /api/v1/points/my`: returnerer en almindelig liste. Hvilke felter har elementerne?
  Appen accepterer både GeoJSON-features og flade objekter med `latitude`/`longitude`.
- `GET /api/v1/favorites`: appen forventer `[{id, name, latitude, longitude, avoid_preference}]`.

## B7: Rate limiting på skrivende endpoints

`POST /api/v1/points` og `POST /api/v1/points/{id}/verify` kan kaldes uden begrænsning. Et nyt
`device_uuid` er gratis, så nogen kan oprette mange enheder og spamme punkter eller stemmer.
Overvej en grænse pr. IP (fx med `slowapi` eller `limit_req` i NPM), fx 10 indberetninger i timen.
Appen viser HTTP `429` som en almindelig serverfejl. Sig til, hvis der ønskes en særlig besked.

## B8: Rutevejledning på brugerens sprog

Fra trin 1.6 sender appen et ekstra felt i `POST /api/v1/route`:

```json
{ "origin": [55.67, 12.56], "destination": [56.16, 10.20], "avoid_categories": ["ANPR"],
  "device_uuid": "…", "language": "da-DK" }
```

Værdier: `en-US`, `da-DK`, `de-DE`, `sv-SE`, `nb-NO`, `nl-NL`, `fr-FR`, `es-ES` (appens valgte sprog).
FastAPI ignorerer i dag ukendte felter, så det virker allerede uden ændring, men instruktionerne
(`maneuvers[].instruction`) kommer så på Valhallas standardsprog.

**Rettelse:** tilføj `language: Optional[str] = None` til request-modellen, og send den videre til begge
Valhalla-kald som `"directions_options": {"language": language or "en-US", "units": "kilometers"}`.
Valhalla understøtter alle otte sprogkoder ovenfor.

**Accepttest:**
```bash
curl -s -X POST https://nav.blitzen.dk/api/v1/route -H 'Content-Type: application/json' \
  -d '{"origin":[55.676,12.568],"destination":[55.69,12.55],"avoid_categories":[],"device_uuid":"00000000-0000-4000-8000-000000000000","language":"da-DK"}' \
  | jq -r '.normal_route.maneuvers[0].instruction'
# Forventet: dansk tekst, fx "Kør mod nord på …"
```

## B9: Store fotos gennem proxyen

Fra trin 1.7 kan appen sende fotos direkte fra kameraet. Som standard sendes originalen (typisk 3–12 MB,
JPEG eller HEIC), så backenden selv kan lave 50 m-tjekket på EXIF og derefter fjerne EXIF, som briefen
beskriver. Nginx' standardgrænse for request-størrelse er 1 MB. Er den ikke hævet i Nginx Proxy Manager,
afvises uploads med HTTP 413, og appen viser "Noget gik galt".

**Rettelse:** i Proxy Host #30 → *Advanced*:
```nginx
client_max_body_size 20m;
```
og tjek, at FastAPI accepterer `image/jpeg`, `image/png`, `image/webp` og `image/heic` (fotos fra iPhone-delte
billeder og nogle Android-kameraer er HEIC).

**Accepttest:**
```bash
head -c 8000000 /dev/urandom > /tmp/big.jpg   # ikke et gyldigt billede: forvent 4xx fra FastAPI, ikke 413 fra Nginx
curl -s -o /dev/null -w "%{http_code}\n" -F category=CCTV -F latitude=55.676 -F longitude=12.568 \
  -F device_uuid=00000000-0000-4000-8000-000000000000 -F photo=@/tmp/big.jpg https://nav.blitzen.dk/api/v1/points
# Forventet: ikke 413
```

Se også beslutningen om EXIF under [Beslutninger](#beslutninger).

## Beslutninger

**EXIF på fotos (besluttet 2026-12-06):** appen sender originalfotoet med EXIF, så backenden kan lave
50 m-tjekket til verificering. Backenden **skal** derefter fjerne al EXIF, før fotoet gemmes eller
serveres under `photo_url`. Appen fortæller brugeren dette. (`PhotoStore.STRIP_EXIF_ON_DEVICE = false`.)

**Accepttest:** indberet et punkt med et kamerafoto med GPS, hent fotoet via `photo_url`, og tjek at
`exiftool billede.jpg | grep -i gps` ikke finder noget.

---

## Ændringslog

| Dato | Appens trin | Ændring i dette dokument |
|---|---|---|
| 2026-12-06 | 1.2 | Oprettet med B1–B7 |
| 2026-12-06 | 1.3 | Ingen nye backend-krav (onboarding og indstillinger er rent lokale) |
| 2026-12-06 | 1.4 | Ingen nye krav. Kortet bruger eksisterende `GET /points`, `POST /points/{id}/verify` (409 vises pænt) og `DELETE /points/my/{id}`. Kortfliser hentes fra OpenFreeMap, ikke fra backenden |
| 2026-12-06 | 1.5 | Ingen nye krav. Nærhedsadvarsler henter punkter i en radius af ca. 5 km om brugeren via `GET /points` (højst hvert 5. minut, eller når brugeren har flyttet sig ca. 1,7 km) |
| 2026-12-06 | 1.6 | Ruteplanlægning og adressesøgning bygget. **B1 er nu påkrævet** for adressesøgning (uden den viser appen en forklaring og tilbyder kort/koordinater/favoritter). Ny **B8**: appen sender `language` med rutekaldet |
| 2026-12-06 | 1.7 | Indberetning bygget mod eksisterende `POST /points` (multipart). Ny **B9** (uploadgrænse i NPM). EXIF besluttet: sendes til backenden, der verificerer og derefter fjerner det |
