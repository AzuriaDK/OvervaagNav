# Noter til AI-agenter og udviklere

OvervaagNav er en privatlivsfokuseret Android-app (Kotlin, Jetpack Compose, Hilt). Se `README.md` for
overblik og status på Fase 1.

## Arbejdsdeling

- **Appen** udvikles i dette repo, ét trin pr. pull request (`fase1/1.x-…`).
- **Backenden** (FastAPI, PostGIS og Valhalla på Unraid, `https://nav.blitzen.dk/`) ligger ikke i dette
  repo. Alt, appen har brug for i backenden, står i **[`docs/BACKEND_CHANGES.md`](docs/BACKEND_CHANGES.md)**
  med kode, konfiguration og accepttests. Opdatér status-kolonnen og ændringsloggen dér, når et punkt
  er gennemført.
- **Installation og test på telefon:** **[`docs/TESTING.md`](docs/TESTING.md)**, inklusive en
  testtjekliste pr. trin.

## Konventioner

- Pakker: `domain/` (rene modeller og interfaces, ingen Android-UI), `data/` (Retrofit, DataStore,
  repository-implementationer), `location/`, `ui/` (én pakke pr. skærm), `di/`.
  Forretningslogik må ikke afhænge af `ui/`, så den kan genbruges i Android Auto (Fase 2).
- Alle brugertekster ligger i `res/values*/strings.xml` på 8 sprog: en (fallback), da, de, sv, nb, nl,
  fr og es. Nye strenge skal findes i alle 8 filer, ellers fejler lint.
- Ingen Google Play Services, ingen analytics og ingen tredjepartskald fra telefonen. Netværk går kun til
  `nav.blitzen.dk` (og kortfliser fra OpenFreeMap fra trin 1.4).
- `compileSdk`/`targetSdk` 34. Biblioteker, der kræver `compileSdk` 35, kan ikke bruges uden at hæve
  den.
- CI (`.github/workflows/android.yml`) skal være grøn: enhedstests, `assembleDebug` og `lintDebug`.
