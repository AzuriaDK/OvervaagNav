# Installation og test på telefon

Vejledning til at bygge OvervaagNav fra GitHub og installere den på en Android-telefon (Android 8.0+).

## Hvilken version skal testes?

Hvert trin i Fase 1 er en pull request, som bygger på den forrige (#1 → #2 → #3 …). Når en PR er
merget til `main`, testes `main`. Ellers testes den nyeste PR-branch, fx `fase1/1.3-onboarding`.

## Mulighed A: Hent færdig APK fra GitHub Actions (anbefalet)

CI bygger en debug-APK for hver push og PR og gemmer den som artifact `overvaagnav-debug`.

```bash
# Nyeste vellykkede kørsel for en branch
BRANCH=fase1/1.3-onboarding
RUN_ID=$(gh run list -R AzuriaDK/OvervaagNav -b "$BRANCH" -s success -L 1 --json databaseId -q '.[0].databaseId')
gh run download "$RUN_ID" -R AzuriaDK/OvervaagNav -n overvaagnav-debug -D ./apk
adb install -r ./apk/app-debug.apk
```

Uden `gh`: åbn kørslen under *Actions* på GitHub, og hent `overvaagnav-debug` nederst på siden.

## Mulighed B: Byg selv

Kræver JDK 17 og Android SDK med platform 34 (Android Studio har begge med).

```bash
git clone https://github.com/AzuriaDK/OvervaagNav.git && cd OvervaagNav
git checkout fase1/1.3-onboarding      # eller main
./gradlew testDebugUnitTest            # enhedstests
./gradlew installDebug                 # bygger og installerer på tilsluttet telefon
```

## Telefonen

1. Slå *Udviklerindstillinger* til (tryk 7 gange på *Buildnummer*), og slå *USB-fejlfinding* eller
   *Trådløs fejlfinding* til.
2. Tjek forbindelsen med `adb devices`.
3. Alle debug-builds er signeret med samme nøgle (`app/debug.keystore`). En ny version kan derfor
   installeres oven på den gamle med `adb install -r`, og `device_uuid` og indstillinger bevares.
   Kun ved fejlen `INSTALL_FAILED_UPDATE_INCOMPATIBLE` (fx en meget gammel build): `adb uninstall dk.blitzen.overvaagnav`.

Logs fra appen, inklusive HTTP-kald (kun i debug):
```bash
adb logcat --pid=$(adb shell pidof dk.blitzen.overvaagnav) | grep -E "okhttp|OvervaagNav|AndroidRuntime"
```

## Testtjekliste

Kryds af for det trin, der testes. Tidligere trin bør stadig virke.

### Trin 1.1: Fundament
- [ ] Appen starter med mørkt tema og ikonet med det overstregede øje.
- [ ] Indstillinger → Sprog: skift til hvert af de 8 sprog. Teksterne skifter med det samme.
- [ ] *Systemets sprog* følger telefonens sprog igen.
- [ ] Android 13+: sproget kan også ændres under *Systemindstillinger → Apps → OvervaagNav → Sprog*.

### Trin 1.2: Datalag
Ingen nye skærme. Tests: `./gradlew testDebugUnitTest`. Backenden kan tjekkes med:
```bash
curl -s "https://nav.blitzen.dk/api/v1/health"
curl -s "https://nav.blitzen.dk/api/v1/points?min_lat=54.5&min_lon=8&max_lat=57.8&max_lon=15.2" | jq '.features | length'
```

### Trin 1.3: Onboarding og indstillinger
- [ ] Første opstart (eller efter *Ryd data*) viser onboarding: sprog → kortområde → regler → position.
- [ ] Sprogvalg i onboarding skifter sprog med det samme, og man bliver på samme side.
- [ ] Hver af de 5 kategorier kan sættes til *Vis kun* / *Advar* / *Undgå*.
- [ ] Positionsskærmen: *Giv adgang* viser Androids dialog. Status vises for præcis, omtrentlig og
      afvist position. Ved permanent afvisning åbner *Åbn indstillinger* appens systemside.
- [ ] Man kan gøre onboarding færdig uden at give adgang til position.
- [ ] Efter *Kom i gang* vises hovedskærmen, og onboarding vises ikke igen ved genstart.
- [ ] Indstillinger: regler, advarselsafstand (100–1000 m), lyd, *Hvornår skal der advares* og
      kortområde gemmes og huskes efter genstart.
- [ ] Indstillinger → *Vis introduktion igen* starter onboarding forfra med de nuværende valg.

Selve advarslerne (inklusive baggrund) kommer i trin 1.5, og kortet i trin 1.4.

## Fejlrapporter

Opret et issue i repoet med telefonmodel, Android-version, trin/branch, hvad der skete, og gerne et
uddrag af `adb logcat`.
