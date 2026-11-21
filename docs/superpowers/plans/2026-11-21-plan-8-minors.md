# GeoTagger Plan 8: Offene Minors aus den Reviews – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Die 14 zurückgestellten Minors, die im Alltag am meisten bringen, in der vom Nutzer bestätigten Reihenfolge (21.11.2026):
- SRTM-Robustheit: 3, 4, 6, 7;
- Ortsermittlung: 11, 12, 14, 20, 21, 24;
- Track-Sync: 25, 26;
- Hauptfenster und Bearbeiten: 29, 30.

Die Nummern sind die der Liste vom 21.11.2026.

**Architecture:**
- **GeoHelper `tf.geo.service`:** `SrtmDownloader` (Namen prüfen, Reste aufräumen, nichts unnötig kopieren, 404 eigens melden), `JdkFileDownload` (eigene Ausnahme für 404), Geocoder (Meldungen, Stadtteil zur eigenen Stadt, Nicht-JSON-Fehler).
- **GeoTagger:**
  - `enrich.PlaceEnricher`, `enrich.PlaceChoices`;
  - Controller: „Find altitude“ merkt sich ESA-404; Sync-Dialog mit Herkunft der Zonen-Vorbelegung; Karte nach „Apply“;
  - `DetailsPane` vergleicht Zahlen nach Wert.

**Tech Stack:** wie bisher.

**Spec:** [2026-11-03-geotagger-design.md](../specs/2026-11-03-geotagger-design.md). Vorgänger: [Plan 7](2026-11-19-plan-7-filter-hoehe-feinschliff.md).

## Global Constraints

- Alle Global Constraints der Pläne 5–7 gelten weiter:
  - Lizenzkopf in jeder `.java`-Datei;
  - Javadoc vollständig;
  - keine Compiler-Warnungen, auch in Tests;
  - kein Netz in Tests;
  - UI-Tests gezielt per `--tests`, die gesamte Suite vor und nach dem Abschluss-Review; nie `build` zusammen mit `--tests`;
  - Arbeit direkt auf `master`, Pushes macht der Nutzer;
  - UI-Tests drücken Knöpfe mit `fire()` statt Robot-Klick, wo Klicks verloren gingen.
- **GeoHelper zuerst** (Task 1–2), `gradlew build` installiert nach mavenLocal; danach GeoTagger.
- **Danach** bringt der Nutzer Vorschläge für UI-Anpassungen ein (21.11.2026). Dieser Plan ändert am Layout nur, was die Minors verlangen.

## Review Focus

1. **Kachelnamen-Prüfung:** Kleingeschriebene ESA-Namen (`n46e011.SRTMGL1.hgt`) und Namen in Unterordnern (`L32/N46E011.hgt`) gelten weiter. Nur Namen, die nicht `[NS]dd[EW]ddd` sind, werden übersprungen. → `SrtmDownloaderTest.onlyTileNamesAreWritten` (Task 1)
2. **Aufräumen löscht nichts Fremdes:** nur `*.hgt.part` im SRTM-Ordner und eigene Zips (`geohelper-srtm-*.zip`) im Temp-Ordner, die älter als 1 Stunde sind. → `SrtmDownloaderTest.leftoversAreRemovedOthersStay` (Task 1)
3. **Ein 404 ist nicht für immer:** Die gemerkte Liste „ESA hat diese Kachel nicht“ verfällt nach 30 Tagen. → `EsaMissingTilesTest.entriesExpireAfter30Days` (Task 3)
4. **Stadtteil ohne Koordinaten in der Antwort:** Er wird wie bisher der nächsten Stadt zugeordnet. → `GeoNamesReverseGeocoderTest.districtWithoutCoordinatesKeepsNearestCity` (Task 2)
5. **Zahlenvergleich im Edit-Dialog:**
   - „(different)“ und leere Felder verhalten sich wie bisher;
   - `46,5` statt `46.5` ist keine Änderung;
   - `46,51` ist eine.
   → `DetailsPaneValueTest` (Task 6)

---

### Task 1: GeoHelper – SRTM-Download robust (Minors 3, 4, 6, 7a)

**Files:**
- Modify: `SrtmDownloader.java`, `JdkFileDownload.java`
- Create: `FileNotOnServerException.java`
- Test: `SrtmDownloaderTest`, `JdkFileDownloadTest`

**Interfaces (Produces):**
- **3 – Namen prüfen:** Ein Eintrag wird nur geschrieben, wenn sein Name (Großbuchstaben, ohne Endungen) `[NS]\d{2}[EW]\d{3}` ist. Andere `.hgt`-Einträge werden übersprungen, z. B. `readme.hgt`.
- **4 – Reste aufräumen:**
  - Temp-Zips mit dem Präfix `geohelper-srtm-`;
  - vor jedem `download(...)` werden `*.hgt.part` im SRTM-Ordner und `geohelper-srtm-*.zip` im Temp-Ordner gelöscht, wenn sie älter als 1 Stunde sind;
  - `static void removeLeftovers(Path folder, Path tempFolder, Instant now)` ist package-private, damit Tests sie prüfen können.
- **6 – nichts unnötig kopieren:** `extract(zip, folder, SrtmFormat sourceFormat)`. Bei einer SRTM3-Quelle wird eine vorhandene gültige Kachel ohne Kopie übersprungen; bei SRTM1 wie bisher (SRTM3 wird ersetzt, SRTM1 bleibt).
- **7a – 404 eigens melden:**
  - `public class FileNotOnServerException extends IOException` mit `URI uri()`;
  - `JdkFileDownload` wirft sie bei HTTP 404;
  - `SrtmDownloader.Result` bekommt `List<String> notOnServer`: die Kacheln, deren Quelle 404 lieferte;
  - der Javadoc von `Result` und `sources` wird an die Bedeutung seit Plan 7 angepasst (Minor 8, gleiche Datei).

- [ ] **Step 1: Fehlschlagende Tests:**
  - `onlyTileNamesAreWritten`: Zip mit `L32/N46E011.hgt`, `n47e011.SRTMGL1.hgt`, `readme.hgt` → im Ordner nur `N46E011.hgt` und `N47E011.hgt`.
  - `leftoversAreRemovedOthersStay`:
    - im Ordner `N46E011.hgt.part` (2 h alt), `N47E011.hgt.part` (5 min alt) und `notes.part`;
    - im Temp-Ordner `geohelper-srtm-1.zip` (2 h alt) und `other.zip` (2 h alt);
    - erwartet: nur die beiden 2 h alten eigenen Dateien sind weg.
  - `existingSrtm3TilesOfABlockAreNotCopied`: Ordner mit N47E011 als SRTM3, dessen Änderungszeit vorher gemerkt wird. Ein SRTM3-Block mit N46E011 und N47E011 → N47E011 unverändert (Änderungszeit gleich), N46E011 neu.
  - `notFoundIsReported`: Der Fake wirft `FileNotOnServerException` für N43E008 → `result.notOnServer()` = `[N43E008]`, N43E009 wird geladen.
  - `JdkFileDownloadTest.notFoundIsItsOwnException`: Ein lokaler Server antwortet mit 404 → `FileNotOnServerException`.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build` in GeoHelper grün.
- [ ] **Step 5: Commit** `"SRTM: only tile names, leftovers removed, no needless copies, 404 reported as such"`

---

### Task 2: GeoHelper – Meldungen und Stadtteile (Minors 12, 20, 24)

**Files:**
- Modify: `GeoNamesReverseGeocoder.java`, `MapboxReverseGeocoder.java`, `OpenRouteServiceElevationProvider.java`, `GeoServiceException.java`
- Test: `GeoNamesReverseGeocoderTest`, `MapboxReverseGeocoderTest`, `OpenRouteServiceElevationProviderTest`

**Interfaces (Produces):**
- **12:** `static String GeoServiceException.describe(Throwable cause)` liefert die Meldung, ohne Meldung den einfachen Klassennamen, z. B. `"ConnectException"`. Alle drei Dienste nutzen sie in „… not reachable: …“.
- **20:** Ein Stadtteil (PPLX) bekommt als Stadt die Stadt der Antwort, die **ihm** am nächsten liegt, nach `lat`/`lng` der Einträge. Fehlen dem Stadtteil oder allen Städten die Koordinaten, gilt wie bisher die dem Foto nächste Stadt.
- **24:** Eine Antwort mit Status ≠ 200, die kein JSON ist, meldet `"GeoNames request failed (HTTP <status>)"`, nicht „invalid JSON“. Für Mapbox gilt dasselbe, falls es denselben Weg hat (beim Umsetzen prüfen).

- [ ] **Step 1: Fehlschlagende Tests:**
  - `GeoNamesReverseGeocoderTest.unreachableWithoutMessageNamesTheException`: `FakeTransport` wirft `new IOException()` ohne Meldung → Meldung endet auf `"IOException"`, nicht auf `"null"`. Dasselbe in den Tests von Mapbox und openrouteservice.
  - `GeoNamesReverseGeocoderTest.districtBelongsToItsOwnCity`:
    - Antwort: `Rondò` (PPLX, 45.53/9.23, 0.4 km), `Mailand` (PPLA, 45.46/9.19, 1.0 km), `Sesto San Giovanni` (PPLA3, 45.53/9.23, 1.5 km);
    - erwartet: der erste Eintrag ist `Place(..., city "Sesto San Giovanni", sublocation "Rondò")`.
  - `districtWithoutCoordinatesKeepsNearestCity`: wie bisher ohne `lat`/`lng`.
  - `nonJsonErrorShowsTheStatus`: 503 wird wie bisher wiederholt; 400 mit `"<html>Bad Request</html>"` → `FAILED`, Meldung enthält `"HTTP 400"`.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build` in GeoHelper grün.
- [ ] **Step 5: Commit** `"Services: message for exceptions without text, district with its own city, non-JSON errors with status"`

---

### Task 3: GeoTagger – Kacheln, die ESA nicht hat (Minor 7b)

**Files:**
- Create: `main/EsaMissingTiles.java`
- Modify: `GeoTaggerPreferences.java` (`SRTM1_NOT_AT_ESA`, `String`, `""`), `GeoTagger.java` (`findAltitudes`, `downloadTiles`)
- Test: `EsaMissingTilesTest`, `GeoTaggerAltitudeUiTest`

**Interfaces (Produces):**
- `final class EsaMissingTiles` (package-private):
  - `static Set<String> load(LocalDate today)` und `static void add(Collection<String> tiles, LocalDate today)`;
  - gespeichert als `N43E008=2026-11-21;N44E008=…`;
  - Einträge älter als 30 Tage fallen beim Laden weg.
- **`findAltitudes`:**
  - Upgrades ohne die gemerkten Kacheln.
  - Fehlende Kacheln, die ESA nicht hat, werden als **SRTM3-Block** geladen, auch wenn SRTM1 eingestellt ist. Dafür ruft `downloadTiles` den Downloader je Format einmal auf und fasst die Ergebnisse zusammen.
  - `Result.notOnServer` einer SRTM1-Anfrage kommt in `EsaMissingTiles.add`.

- [ ] **Step 1: Fehlschlagende Tests:**
  - `EsaMissingTilesTest`: `storedTilesComeBack`; `entriesExpireAfter30Days` (am 21.11. gemerkt, am 22.12. weg, am 20.12. noch da); `unknownTextIsIgnored`.
  - `GeoTaggerAltitudeUiTest.tileNotAtEsaIsNotOfferedAgain`:
    - SRTM1 eingestellt, SRTM3-Kachel im Ordner;
    - der Fake wirft für die ESA-Adresse `FileNotOnServerException`;
    - erwartet: Die Warnung nennt 404, `EsaMissingTiles.load` enthält die Kachel, und ein neuer Controller (die Einstellung bleibt) fragt nicht mehr. Im Test genügt der zweite Lauf, weil die Liste aus den Einstellungen kommt.
  - `missingTileNotAtEsaComesAsSrtm3`: Die Kachel ist gemerkt und fehlt im Ordner → die Rückfrage nennt sie, der Download geht an die viewfinderpanoramas-Adresse.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerAltitudeUiTest` grün.
- [ ] **Step 5: Commit** `"Find altitude: tiles ESA doesn't have are remembered for 30 days and come as SRTM3"`

---

### Task 4: GeoTagger – Ortsermittlung (Minors 11, 14, 21)

**Files:**
- Modify: `enrich/PlaceEnricher.java`, `enrich/PlaceChoices.java`
- Test: `PlaceEnricherTest`, `PlaceChoicesTest`

**Interfaces (Produces):**
- **11:** Nach einem Abbruch (Quota, Konfiguration) bekommen Zellen aus dem Cache weiter ihren Ort und zählen nicht als „failed“. Die Prüfung auf den Cache kommt vor `stopped`.
- **14:** Leere Antworten werden nicht im Cache gemerkt; der nächste Lauf fragt erneut.
- **21:** „Use for all“ trifft eine andere Gruppe nur bei gleichem Ländercode, gleicher Region und gleicher Stadt, nicht schon bei gleichem Stadtnamen.

- [ ] **Step 1: Fehlschlagende Tests:**
  - `PlaceEnricherTest.cachedCellsCountAfterAStop`: Cache mit Zelle B; Zelle A wirft `QUOTA_EXCEEDED`, Reihenfolge A, B → B hat ihren Ort, nur A ist `failed`.
  - `PlaceEnricherTest.emptyAnswersAreNotCached`: Der Fake liefert `[]` → der Cache bleibt ohne Eintrag für die Zelle.
  - `PlaceChoicesTest.sameCityNameInAnotherStateIsNoMatch`: gewählt „San Martino“ in Trentino; Kandidaten der anderen Gruppe „San Martino“ in Toskana → die beste Antwort der anderen Gruppe.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build` grün.
- [ ] **Step 5: Commit** `"Find place: cached cells after a stop, empty answers not cached, use for all needs the same region"`

---

### Task 5: GeoTagger – Track-Sync (Minors 25, 26)

**Files:**
- Modify: `sync/SyncParameters.java`, `main/GeoTagger.java` (`trackSync`, `openSyncDialog`), `main/SyncDialog.java`
- Test: `SyncParametersTest`, `GeoTaggerSyncUiTest`

**Interfaces (Produces):**
- **25:**
  - `record ZoneSuggestion(ZoneId zone, Source source)` mit `enum Source { MAKER_NOTES, FILES, SYSTEM }`;
  - `SyncParameters.suggestCameraZone(files, makerZones, fallback)` ersetzt `suggestedCameraZone` (gleiche Reihenfolge);
  - die Herstellerzonen werden aus den **Kameradateien** des anfänglichen Dialog-Umfangs gelesen (Bilder mit lokaler Zeit ohne `OffsetTimeOriginal`, höchstens 20), nicht aus den ersten 20 gelisteten;
  - der Dialog zeigt neben der Zone `#syncZoneSource`: „from the camera (maker notes)“, „from the files' OffsetTimeOriginal“ bzw. „system time zone“; nach einer Änderung der Zone von Hand leer.
- **26:** Nach „Apply“ passt die Karte auf die Dateien, die eine Position bekommen haben (`mapPane.fitToFiles`).

- [ ] **Step 1: Fehlschlagende Tests:**
  - `SyncParametersTest`: `suggestionTellsItsSource` (drei Fälle).
  - `GeoTaggerSyncUiTest.zoneSourceIsShown`: ohne Herstellerzone und ohne Offset → „system time zone“; nach dem Setzen der Zone leer.
  - `GeoTaggerSyncUiTest.mapIsFittedAfterApply`: nach „Apply“ zeigt die Karte `a.jpg` (über das JavaScript der Karte, wie in `GeoTaggerPlaceUiTest`, z. B. `geoMap.getBounds().contains(...)`).
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerSyncUiTest` grün.
- [ ] **Step 5: Commit** `"Track sync: zone suggestion from the camera files with its source, map fitted after apply"`

---

### Task 6: GeoTagger – Hauptfenster und Bearbeiten (Minors 29, 30)

**Files:**
- Modify: `GeoTagger.java` (`confirmUnsavedChanges`, `includeSubfoldersChanged`, `saveChanges`), `DetailsPane.java`
- Test: `GeoTaggerUiTest` bzw. `GeoTaggerSaveUiTest` (wo das Speichern getestet wird), `DetailsPaneValueTest` (neu, ohne UI: statische Hilfsmethode)

**Interfaces (Produces):**
- **29:**
  - `confirmUnsavedChanges(Runnable proceed, Runnable notProceeded)`: `notProceeded` läuft bei „Cancel“ **und** wenn das Speichern scheitert.
  - `includeSubfoldersChanged` setzt damit das Häkchen zurück.
- **30:**
  - `static boolean DetailsPane.sameValue(Field field, String text, String shown)`: wahr, wenn beide Texte geparst denselben Wert ergeben, z. B. `46,5` und `46.5`.
  - Für „(different)“ oder nicht parsebaren Text gilt der Textvergleich wie bisher.
  - `isChanged` nutzt das: Das Edit-Fenster erzeugt keinen leeren Undo-Schritt mehr.

- [ ] **Step 1: Fehlschlagende Tests:**
  - `DetailsPaneValueTest`:
    - `sameNumberInAnotherForm`: Breite `46,5` gegen `46.5`;
    - Höhe `1200` gegen `1200.0`;
    - `differentNumber`: `46,51` gegen `46.5`;
    - `differentStaysText`: „(different)“.
  - UI-Test `subfolderCheckGoesBackWhenSavingFails`:
    - eine Datei mit Änderung, die Datei schreibgeschützt (`File.setReadOnly`, im `@TempDir`);
    - Häkchen „Include subfolders“ klicken, „Save“ wählen;
    - erwartet: Das Speichern scheitert und das Häkchen ist wieder wie vorher.
    - Gelingt das Schreibschützen auf dem Testrechner nicht, bricht der Test per Assumption ab.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach die betroffenen UI-Klassen grün.
- [ ] **Step 5: Commit** `"Main window: subfolder check box back when saving fails, equal numbers aren't a change"`

---

### Task 7: Spec, README, Suite, manuelle Prüfung

- [ ] **Step 1: Spec:**
  - „Datenfluss 3. Anreichern“: ESA-404 gemerkt (30 Tage), SRTM3 als Ersatz, leere Antworten nicht im Cache, Stadtteil zur eigenen Stadt, „Use for all“ mit Region;
  - „Track-Sync-Dialog“: Herkunft der Vorbelegung, Karte nach „Apply“;
  - „Fehlerbehandlung“: Meldungen ohne Text.
- [ ] **Step 2: README:** GeoHelper (`FileNotOnServerException`, Aufräumen) und GeoTagger kurz.
- [ ] **Step 3:** `.\gradlew.bat build uiTest` in GeoTagger → alles grün.
- [ ] **Step 4: Commit** `"Spec and README: minors of plan 8"`
- [ ] **Step 5: Manuell prüfen (Nutzer):**
  1. „Find place“ in Mailand (Testordner, Bahnhof/Sesto): Stadtteile haben ihre eigene Stadt.
  2. „Find altitude“ für eine Küstenkachel, die ESA nicht hat (falls vorhanden): einmal 404, danach keine Rückfrage mehr.
  3. Track-Sync-Dialog mit den Canon-Fotos: Die Zone zeigt „from the camera (maker notes)“; nach „Apply“ zeigt die Karte die Fotos.
  4. Im Edit-Dialog `46,5` statt `46.5` tippen → OK erzeugt keinen Undo-Schritt.
