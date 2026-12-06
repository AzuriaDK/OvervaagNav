# Backend: adressesøgning (`GET /api/v1/geocode`)

Appen søger adresser ("Vesterbrogade 1, København") gennem jeres egen backend. Endpointet er en tynd
proxy foran [Photon](https://github.com/komoot/photon), en open source-geokoder bygget på OpenStreetMap.
Danske adresser i OSM er meget komplette, fordi de løbende importeres fra Danmarks Adresseregister.

## Kontrakt (det appen forventer)

```
GET /api/v1/geocode?q=vesterbrogade 1 kbh&limit=8&lat=55.68&lon=12.57
```

| Parameter | | |
|---|---|---|
| `q` | påkrævet | 3–200 tegn |
| `limit` | valgfri | 1–10, default 8 |
| `lat`, `lon` | valgfri | Sortér nære resultater først. Appen afrunder selv til 2 decimaler (~1 km) |

Svar `200` – en liste (tom liste ved ingen fund):

```json
[
  {
    "label": "Vesterbrogade 1, 1620 København V",
    "street": "Vesterbrogade",
    "housenumber": "1",
    "postcode": "1620",
    "city": "København V",
    "latitude": 55.6750,
    "longitude": 12.5670
  }
]
```

Fejl: `422` ved ugyldige parametre (FastAPI-standard), `502` hvis geokoderen ikke svarer.

Bemærk: appen sender **ikke** `device_uuid` med, så søgninger kan ikke kobles til en enhed. Endpointet
bør heller ikke logge søgeteksten.

## Installation

1. Kopiér [`geocode.py`](geocode.py) til `/mnt/user/appdata/overvaag-nav/api/`.
2. Tilføj `httpx` til API'ets requirements, hvis den ikke allerede er der.
3. I FastAPI-appen:
   ```python
   from geocode import router as geocode_router
   app.include_router(geocode_router)
   ```
4. Genstart `overvaag_api`, og tjek `https://nav.blitzen.dk/api/v1/geocode?q=Rådhuspladsen`.

## Upstream: offentlig Photon nu, egen Photon senere

Som standard bruger endpointet den offentlige `https://photon.komoot.io`. Den er en gratis demo-server
med fair-use: proxyen begrænser derfor kald til ca. 1 pr. sekund og cacher svar i 24 timer.

Når appen får flere brugere, kan Photon køre som en container ved siden af Valhalla. Sæt så
`PHOTON_URL=http://photon:2322` på `overvaag_api`. Ingen ændringer i appen.

Andre muligheder, der blev fravalgt:
- **DAWA** (Danmarks Adressers Web API) er lukket i 2026.
- **Nominatim** (openstreetmap.org) fraråder søgning-mens-du-skriver fra apps i sin brugspolitik.
- **Direkte fra appen til Photon** ville afsløre brugerens IP-adresse over for en tredjepart.
