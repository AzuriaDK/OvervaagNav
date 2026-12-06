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

Selve advarslerne (inklusive baggrund) kommer i trin 1.5.

### Trin 1.4: Hovedkort
Kræver internet (kortfliser fra OpenFreeMap, punkter fra `nav.blitzen.dk`).
- [ ] Kortet vises i mørk stil og starter over det valgte kortområde (Danmark/Norden/Europa).
- [ ] Nederst til venstre ses OpenStreetMap/OpenFreeMap-kreditering (i-knappen) og ikke dækket af knapper.
- [ ] Med positionstilladelse: blå prik for din position. Første gang centreres kortet på dig.
      Når du kører, vises en lille pil i kørselsretningen.
- [ ] *Centrer på mig* følger din position. Trækker du i kortet, stopper følgningen (knappen skifter ikon).
- [ ] Uden tilladelse: *Centrer på mig* viser en besked med knappen *Åbn appens indstillinger*.
- [ ] Overvågningspunkterne i København og Odense vises med kategoriens farve og ikon:
      hvid kant = bekræftet, stiplet grå kant = afventer, mørk markør = bestridt.
      Punkter med retning har en lys kile, der peger i udstyrets retning.
- [ ] Zoomet helt ud (fx hele Europa) vises "Zoom ind for at se overvågningspunkter".
- [ ] Banneret "Henter overvågningspunkter…" vises kort ved panorering til et nyt område.
- [ ] Flytilstand: banneret viser fejl med *Prøv igen*. Slå netværk til igen, og tryk på *Prøv igen*.
- [ ] Tryk på et punkt: detaljeark med kategori, status, kommentar, evt. foto, retning, dato og antal stemmer.
- [ ] *Bekræft* / *Er der ikke*: første gang "Tak! Din stemme er registreret." Anden gang på samme punkt:
      "Du har allerede stemt på dette punkt." (backendens HTTP 409).
- [ ] Et punkt, du selv har indberettet, viser *Din indberetning* og *Slet min indberetning* i stedet for stemmeknapper.
      (Kan testes fuldt i trin 1.7, eller ved at oprette et punkt med `curl` og dit `device_uuid`.)
- [ ] *Indberet*, *Planlæg rute* og *Favoritter* viser "Kommer i en senere version" (trin 1.6 og 1.7).
- [ ] Skift sprog i Indstillinger, og gå tilbage: kortet og alle tekster er stadig korrekte.
- [ ] Lås skærmen et minut, og lås op: kortet og positionen genoptages uden fejl.

### Trin 1.5: Nærhedsadvarsler
Kræver en tur forbi et kendt punkt, eller en falsk GPS-position: *Udviklerindstillinger → Vælg app til
imiteret placering* med en app som "Fake GPS",. Appen selv skal ikke ændres.
Seed-punkterne ligger bl.a. på Rådhuspladsen (55.679, 12.569).
- [ ] Med kategorien sat til *Advar* (eller *Undgå*): inden for advarselsafstanden (standard 300 m)
      vises et banner øverst med kategori og afstand, og der siges fx "Nummerpladescanner om 250 meter"
      på appens sprog.
- [ ] Mangler telefonen en stemme til sproget, afspilles et kort bip i stedet.
- [ ] *Lydadvarsel* slået fra i Indstillinger: kun banner, ingen lyd.
- [ ] Samme punkt annonceres højst én gang pr. 10 minutter; banneret bliver stående, mens man er tæt på.
- [ ] Banneret forsvinder, når man er ca. 20 % længere væk end advarselsafstanden.
- [ ] Under kørsel advares kun om punkter foran (ikke dem, man lige har passeret), undtagen inden for 60 m.
- [ ] Kategori sat til *Vis kun* og punkter med status *Bestridt* giver ingen advarsel.
- [ ] Tryk på banneret åbner punktets detaljeark.
- [ ] *Kun når appen er åben*: gå til hjemmeskærmen. Der kommer ingen advarsler, og GPS-ikonet forsvinder.
- [ ] *Også i baggrunden*: Android 13+ spørger om notifikationer. Når kortet åbnes, vises en fast
      notifikation "OvervaagNav advarer om overvågning".
      Gå til hjemmeskærmen eller sluk skærmen: advarsler kommer stadig som tale og som notifikation.
- [ ] *Stop* i notifikationen stopper baggrundsadvarslerne. De startes igen, næste gang kortet åbnes.
- [ ] Skift tilbage til *Kun når appen er åben*: den faste notifikation forsvinder.
- [ ] Appen beder aldrig om "Tillad hele tiden" (baggrundsposition er bevidst ikke nødvendig).

## Fejlrapporter

Opret et issue i repoet med telefonmodel, Android-version, trin/branch, hvad der skete, og gerne et
uddrag af `adb logcat`.

### Trin 1.6: Ruteplanlægning, adressesøgning og favoritter
Kræver positionstilladelse og GPS. Adressesøgning kræver backend-punkt **B1** i `docs/BACKEND_CHANGES.md`.
- [ ] *Planlæg rute* på kortet åbner søgning. Skriv "Vesterbrogade 1 Kbh": forslag vises efter et øjeblik.
- [ ] Uden B1 på serveren: forklarende tekst om, at adressesøgning ikke er tilgængelig endnu (ingen crash).
- [ ] Skriv koordinater, fx `55.6761, 12.5683`: øverst vises "Kør til 55.67610, 12.56830".
- [ ] *Vælg på kortet*: flyt kortet, så korset er på målet, og tryk *Vælg dette sted*.
- [ ] Under beregning vises "Beregner ruter…" med *Annuller*.
- [ ] Resultat: begge ruter tegnes (rød = hurtigste, grøn = uden om overvågning). Den valgte er tykkest.
      Kortet zoomer, så begge ruter kan ses. Overvågningspunkter på ruten vises.
- [ ] Sammenligningen viser afstand og tid for begge, antal punkter på den hurtigste rute og
      "x km og y min længere" (eller "Ingen omvej nødvendig") for den anden.
- [ ] Er ingen kategorier sat til *Undgå*, forklares det, at ruterne er ens.
- [ ] Stjernen gemmer destinationen som favorit (navn kan rettes). Den findes derefter under *Favoritter*.
- [ ] *Start*: næste instruktion og afstand vises stort øverst; resterende afstand og tid nederst.
      Kortet følger din position. Nærhedsadvarsler virker under navigation.
- [ ] Kør væk fra ruten (over 60 m i 3 positioner): "Du er væk fra ruten" med *Beregn igen*.
- [ ] Ved målet: "Du er fremme". *Afslut* går tilbage til sammenligningen; tilbage-knappen også.
- [ ] Instruktionerne er på appens sprog, når backend-punkt **B8** er lavet (ellers Valhallas standardsprog).
- [ ] *Favoritter* på kortet: listen hentes fra serveren. Tryk planlægger straks rute dertil.
      Papirkurven sletter efter bekræftelse.

### Trin 1.7: Indberetning
- [ ] *Indberet* på kortet åbner indberetning. Kortet øverst centreres på din position; eksisterende punkter
      i nærheden vises, når der er zoomet ind.
- [ ] Flyt kortet: koordinaterne under kortet følger sigtekornet.
- [ ] *Send indberetning* er først aktiv, når en type udstyr er valgt.
- [ ] Retning: slå til, brug skyderen, eller peg telefonens bagside mod det, udstyret peger på, og tryk
      *Brug kompas*. Pilen og graderne opdateres (geografisk nord, korrigeret for misvisning).
- [ ] Kommentar: højst 500 tegn (tæller vises).
- [ ] *Tag foto* åbner kameraet; annulleres det, sker der intet. *Fra galleri* åbner Androids billedvælger.
- [ ] Foto taget på stedet med position slået til i kameraet: "taget X m fra punktet og kan bekræfte det" (grøn).
      Flyttes sigtekornet over 50 m væk: advarsel om, at det ikke kan bekræfte.
- [ ] Foto fra galleriet: "ingen positionsdata" (Androids billedvælger fjerner positionen). Det kan stadig sendes.
- [ ] Teksten om, at EXIF fjernes på serveren, vises under fotoet.
- [ ] Send med og uden foto: tilbage på kortet "Tak! Din indberetning er sendt …", og punktet vises som
      *Afventer* med stiplet kant. Detaljearket viser *Din indberetning* og *Slet min indberetning*.
- [ ] Stort kamerafoto (5–10 MB) sendes uden fejl. Ved fejl: tjek backend-punkt **B9** (uploadgrænse).
- [ ] Flytilstand under afsendelse: "Ingen forbindelse. Prøv igen." og formularen bevares.
