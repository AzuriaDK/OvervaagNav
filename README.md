# OvervaagNav

Privatlivsfokuseret Android-app til at se, indberette, verificere og navigere uden om overvågningsudstyr i Danmark
(ANPR, CCTV, Wi-Fi/BT-scannere, biometriske kameraer og akustiske sensorer).

Ingen konti, ingen login, ingen tracking. Appen opretter ét anonymt `device_uuid` lokalt ved første opstart.

## Stack

Kotlin · Jetpack Compose (Material 3) · Coroutines/StateFlow · Hilt · Retrofit + OkHttp + kotlinx.serialization ·
DataStore · MapLibre (fra trin 1.4). `compileSdk`/`targetSdk` 34, `minSdk` 26, JDK 17.

Backend: `https://nav.blitzen.dk/` (OpenAPI på `/docs`).

## Struktur

```
dk.blitzen.overvaagnav/
├── data/        remote/ (API, DTO'er), local/ (DataStore, Keystore), repository/
├── domain/      model/ og repository-interfaces – ingen Android-UI-afhængigheder
├── location/    lokation, nærhedsmotor, advarsler (fra trin 1.5)
├── ui/          theme/, components/, navigation/ og én pakke pr. skærm
└── di/          Hilt-moduler
```

Forretningslogikken bor i `domain/`, `data/` og `location/`, så den kan genbruges i Android Auto (Fase 2).

## Byg

```bash
./gradlew assembleDebug        # APK i app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # enhedstests
```

CI (GitHub Actions) kører tests, build og lint på hver PR og uploader debug-APK'en som artifact.

- **Installation og test på telefon:** [docs/TESTING.md](docs/TESTING.md)
- **Ændringer, appen har brug for i backenden:** [docs/BACKEND_CHANGES.md](docs/BACKEND_CHANGES.md)
- **Noter til AI-agenter:** [AGENTS.md](AGENTS.md)

## Fase 1 – status

- [x] 1.1 Fundament: projekt, mørkt tema, 8 sprog med per-app-sprogvalg, Hilt, navigation, `device_uuid`
- [x] 1.2 Datalag: API-klient, repositories, fejlhåndtering
- [x] 1.3 Onboarding og indstillinger
- [x] 1.4 Hovedkort (MapLibre + OpenFreeMap, punkter, detaljer og stemmer)
- [x] 1.5 Nærhedsadvarsler (banner, tale, forgrund/baggrund)
- [ ] 1.6 Ruteplanlægning, adressesøgning og favoritter (kræver backend-endpoint, se [docs/backend/geocode.md](docs/backend/geocode.md))
- [ ] 1.7 Indberetning med foto og EXIF-tjek
