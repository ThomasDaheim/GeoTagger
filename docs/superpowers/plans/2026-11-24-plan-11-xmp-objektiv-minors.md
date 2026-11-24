# GeoTagger Plan 11: XMP, Objektiv aus den Herstellerdaten, Minors – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Die offenen Punkte der Liste vom 24.11.2026, die der Nutzer freigegeben hat (Nummern dieser Liste):
- **3** `.xmp` immer mitlesen; Ort und Koordinaten von dort übernehmen, wenn die Datei sie nicht hat;
- **4** Objektiv aus den Herstellerdaten, wenn sonst nichts da ist – im Hintergrund mit Statusanzeige;
- **6** Rundungsfälle; **7, 13, 17** Testlücken der Pläne 8–10;
- **8** Popup nach Ziehen und Einfügen aktuell; **9** Meldung beim Einfügen; **10** BOM und geschützte Leerzeichen; **11** Kontextmenü per Tastatur; **12** Beschriftung „≤ 10 m“;
- **14** Meer-Kachel nicht bei jedem Start laden; **16** „Use for all“ nach Bearbeiten.

Nicht in diesem Plan: 5 (JavaHelper, mit dem GPXEditor-ToDo), 15 (zurückgestellt), die neuen Ideen (Plan 12).

**Nutzerentscheidungen (24.11.2026):**
- „Wenn es eine XMP mit Info gibt, dann immer mitlesen – nicht nur bei CR2.“ Stehen dort Ort und Koordinaten, die Datei hat sie aber nicht: übernehmen.
- Objektiv aus den Herstellerdaten nur, wenn sonst keins da ist. Die Anzeige wird danach einmal aktualisiert, mit Statusanzeige wie beim Laden. Wird es zu komplex: zurückstellen.
- Beschriftung „bis einschließlich“: der Plan nimmt `≤ 10 m` (der Nutzer fragte nach `<=`; `≤` ist dasselbe Zeichen in schön – siehe „Zur Prüfung“).

**Architecture:**
- **ExifToolHelper:** `readJson` auch ohne `-n`, damit `Composite:LensID` als Name statt als Nummer kommt.
- **GeoTagger `metadata`:** `MetadataReader` liest zu jeder Datei eine vorhandene `.xmp` und gibt deren Werte für fehlende Felder als `Snapshot.xmpValues` mit; `makerLenses` liest Objektivnamen aus den Herstellerdaten.
- **GeoTagger `main`:** Nach dem Laden wird `xmpValues` als ein Undo-Schritt übernommen. Danach liest ein Hintergrundlauf die fehlenden Objektive. Dazu kommen die Minors in Controller, `MapPane`, `PlaceChoices` und `EsaMissingTiles`.

**Tech Stack:** wie bisher.

**Spec:** [2026-11-03-geotagger-design.md](../specs/2026-11-03-geotagger-design.md). Vorgänger: [Plan 10](2026-11-22-plan-10-spalten.md).

## Global Constraints

- Alle Global Constraints der Pläne 5–10 gelten weiter:
  - Lizenzkopf in jeder `.java`-Datei;
  - Javadoc vollständig;
  - keine Compiler-Warnungen, auch in Tests;
  - kein Netz in Tests;
  - UI-Tests gezielt per `--tests`, die gesamte Suite vor und nach dem Abschluss-Review; nie `build` zusammen mit `--tests`;
  - Arbeit direkt auf `master`, Pushes macht der Nutzer;
  - UI-Tests drücken Knöpfe und Menüpunkte mit `fire()` statt Robot-Klick.
- **ExifToolHelper zuerst** (Task 1): `.\gradlew.bat build publishToMavenLocal`, danach GeoTagger mit `--refresh-dependencies`. Die Version zählt nur der Nutzer hoch – es bleibt die aktuelle Entwicklungsversion.
- Gespeichert wird nur auf Kopien; die privaten Beispieldateien sind nicht im Repo (`Assumptions` wie bisher).

## Zur Prüfung durch den Nutzer

Diese Punkte hat der Plan selbst entschieden:
1. **Welche `.xmp`:** `<Name>.xmp` (Lightroom, z. B. `IMG_6046.xmp`) und `<Name.Endung>.xmp` (darktable, z. B. `IMG_6046.CR2.xmp`). Gibt es beide, gilt die darktable-Datei, weil sie eindeutig zu dieser Datei gehört. Bei RAW+JPG mit gleichem Namen gilt eine Lightroom-`.xmp` für beide.
2. **Was übernommen wird:**
   - Koordinaten nur, wenn die Datei gar keine hat;
   - Höhe nur, wenn die Datei keine hat;
   - die fünf Ortsfelder als Block nur, wenn die Datei keines davon hat (kein Mischen von zwei Quellen);
   - die Zeitzone nicht (sie gehört zur Kamera).
   - Die Werte der Datei gewinnen immer.
3. **Übernommene Werte sind ungespeicherte Änderungen** (orange, „Save (n)“). Nach dem Laden entsteht ein Undo-Schritt „Values from .xmp“, und die Statuszeile meldet z. B. `12 files got values from their .xmp - save to write them into the files`. Ctrl+Z nimmt es zurück. Erst „Save“ schreibt die Werte in die Dateien. Ein Ordnerwechsel fragt deshalb nach, wie bei anderen Änderungen.
4. **Kameradaten und Bewertung aus der `.xmp`** füllen nur Lücken: fehlende Werte, Bewertung 0 zählt als fehlend. Bei Sidecar-Formaten (AVI, MTS) bleibt alles wie bisher: Die `.xmp` ist dort der einzige Speicher und gewinnt.
5. **Objektiv aus den Herstellerdaten:**
   - nur für Dateien ohne Objektiv, nach dem Laden im Hintergrund, in Blöcken zu 50 Dateien;
   - Statuszeile `Reading lens names: 50 / 300`;
   - die Liste wird am Ende einmal aktualisiert;
   - man kann währenddessen weiterarbeiten;
   - ein Ordnerwechsel verwirft das Ergebnis;
   - `Unknown (…)` gilt als kein Objektiv;
   - nach dem Speichern behält die Datei den gelesenen Namen, weil GeoTagger das Objektiv nie schreibt.
6. **Beschriftung `≤ 10 m`** statt `<= 10 m`.
7. **Meer-Kachel:** Fehlt eine Kachel auch im SRTM3-Block, wird das 30 Tage gemerkt wie ESAs 404. Der Block wird dann nicht bei jedem Start erneut geladen.

## Review Focus

1. **Die Datei hat Koordinaten, die `.xmp` andere:** Die Werte der Datei bleiben; nichts wird als Änderung markiert. → `MetadataReaderTest.fileValuesWinOverTheXmp` (Task 2)
2. **Ein Ortsfeld in der Datei, andere in der `.xmp`:** kein Mischen – der Ort der Datei bleibt, wie er ist. → `MetadataReaderTest.placeIsTakenOnlyAsABlock` (Task 2)
3. **Ordnerwechsel während der Objektiv-Lauf läuft:** Die neuen Dateien bekommen keine Namen aus dem alten Lauf, und die Statuszeile zeigt den neuen Ordner. → `GeoTaggerLensUiTest.folderChangeDropsTheLensRun` (Task 3)
4. **Einfügen mit Text aus Webseiten:** BOM am Anfang, `45.535, 9.233`, schmales geschütztes Leerzeichen ` ` werden gelesen. → `ClipboardTextTest.invisibleCharactersFromWebPages` (Task 5)
5. **Popup und Ziehen eines anderen Markers:** Das Popup von a.jpg bleibt bei a.jpg, wenn b.jpg gezogen wird; es aktualisiert sich nur bei Änderungen seiner eigenen Datei. → `GeoTaggerMapMenuUiTest.popupShowsTheNewValues` (Task 5)

---

### Task 1: ExifToolHelper – lesbare Werte

**Files (ExifToolHelper):**
- Modify: `tf/exiftool/ExifTool.java`, README
- Test: `ExifToolTest`

**Interfaces (Produces):** `public List<Map<String, Object>> readJson(List<Path> files, List<String> tags, List<String> options, boolean numeric)`. Bei `numeric == false` ohne `-n`. Die bisherigen `readJson`-Varianten rufen sie mit `true` auf.

- [ ] **Step 1: Fehlschlagender Test** `readJsonWithoutNumericGivesPrintedValues`: JPEG mit `-ExifIFD:ExposureTime#=0.0003125` → mit `numeric=false` ist der Wert `"1/3200"`, mit `true` die Zahl 0.0003125.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build publishToMavenLocal` grün.
- [ ] **Step 5: Commit** `"readJson with printed values on request"`

---

### Task 2: `.xmp` immer mitlesen

**Files:**
- Modify: `metadata/FormatProfile.java`, `metadata/MetadataReader.java`, `model/Snapshot.java`, `main/GeoTagger.java` (nach dem Laden)
- Test: `MetadataReaderTest`, `GeoTaggerXmpUiTest` (neu)

**Interfaces (Produces):**
- `static List<Path> FormatProfile.xmpFilesFor(Path file)` liefert `[<Name.Endung>.xmp, <Name>.xmp]`, in dieser Reihenfolge. `sidecarFor` bleibt für das Schreiben bei Sidecar-Formaten.
- **`Snapshot`** bekommt die Komponente `Map<Field, Object> xmpValues`: die Werte aus der `.xmp` für Felder, die die Datei nicht hat (Regeln aus „Zur Prüfung“ 2). Sie ist unveränderlich und ohne `null`. Bei Sidecar-Formaten und ohne `.xmp` ist sie leer. Die bisherigen Konstruktoren setzen sie leer.
- **`MetadataReader`:**
  - liest je Block die vorhandenen `.xmp` mit;
  - bei Nicht-Sidecar-Formaten `xmpValues` nach den Regeln;
  - `PhotoInfo`-Lücken aus der `.xmp` (Bewertung 0 = Lücke);
  - Sidecar-Formate wie bisher, die erste vorhandene der beiden `.xmp`.
- **Controller:** Nach einem erfolgreichen Laden (nicht beim Wiedereinlesen nach dem Speichern) übernimmt er alle `xmpValues` als einen `ChangeFieldsAction("Values from .xmp", …)`. Die Statuszeile meldet `<n> files got values from their .xmp - save to write them into the files`, ohne Treffer nichts.

- [ ] **Step 1: Fehlschlagende Tests:**
  - `MetadataReaderTest`:
    - `xmpFillsMissingCoordinatesAndPlace`: JPEG ohne GPS, `bild.xmp` mit `XMP-exif:GPSLatitude#=46.5`, Länge, `XMP-photoshop:City=Meran` → `original()` ohne Koordinaten; `xmpValues` mit `LATITUDE`, `LONGITUDE`, `CITY`.
    - `fileValuesWinOverTheXmp`: JPEG mit Koordinaten, `.xmp` mit anderen → `xmpValues` leer.
    - `placeIsTakenOnlyAsABlock`: JPEG mit `City=Bozen`, `.xmp` mit `State=Südtirol` → `xmpValues` ohne Ortsfelder.
    - `darktableXmpWinsOverLightroom`: `bild.jpg.xmp` (Meran) und `bild.xmp` (Rom) → `CITY` = Meran.
    - `xmpRatingAndLensFillGaps`: Datei mit Rating 0 und ohne Objektiv, `.xmp` mit `XMP-xmp:Rating=4` und `XMP-exifEX:LensModel=Lens X` → `info().rating()` 4, `lens()` `Lens X`; eine Datei mit Rating 2 behält 2.
  - `GeoTaggerXmpUiTest`:
    - `xmpValuesArePendingAsOneUndoStep`: Ordner mit a.jpg ohne GPS + `a.xmp` mit Koordinaten → nach dem Laden hat a.jpg die Koordinaten als ausstehende Änderung, „Save (1)“, die Statuszeile wie oben; Undo → keine Koordinaten.
    - `savingWritesTheXmpValuesIntoTheFile`: Danach „Save“ (`fire()`) → ExifTool liest die Koordinaten aus a.jpg; nach dem Wiedereinlesen keine neue Änderung.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerXmpUiTest` grün.
- [ ] **Step 5: Commit** `"Read the .xmp of every file: fill missing values, taken as pending changes"`

---

### Task 3: Objektiv aus den Herstellerdaten

**Files:**
- Modify: `metadata/MetadataReader.java`, `model/MediaFile.java`, `main/GeoTagger.java`
- Test: `MetadataReaderTest`, `MediaFileTest`, `GeoTaggerLensUiTest` (neu)

**Interfaces:**
- Consumes: `ExifTool.readJson(…, false)` (Task 1).
- Produces:
  - `Map<Path, String> MetadataReader.makerLenses(List<Path> files, IntConsumer progress)` liest `Composite:LensID` ohne `-fast2` und ohne `-n`, in Blöcken zu `CHUNK_SIZE`. Leere Werte und solche, die mit `Unknown` beginnen, fehlen im Ergebnis.
  - `void MediaFile.setLens(String lens)` ersetzt nur das Objektiv im Original-Snapshot; ausstehende Änderungen bleiben.
  - `MediaFile.replaceOriginal(fresh)` behält ein Objektiv, wenn `fresh` keins hat.
  - **Controller:** Nach dem Laden (und nach der `.xmp`-Übernahme) startet ein Hintergrundlauf für die Dateien mit `info().lens() == null`, aber nicht über `runTask`, also ohne `busy`. Die Statuszeile zeigt `Reading lens names: n / m` über `showStatus`. Am Ende werden die Namen gesetzt, die Tabelle einmal aktualisiert und `Lens names read: <k> of <m> files` gemeldet. Ein neues Laden erhöht `loadGeneration` und verwirft das Ergebnis.
  - Für Tests (package-private): `Future<?> lensRunIdle()` wie `clipboardReaderIdle`.

- [ ] **Step 1: Fehlschlagende Tests:**
  - `MetadataReaderTest.canonSampleLensFromTheMakerNotes` (mit `Assumptions`): `IMG_6046.CR2` → `TAMRON 18-400mm F/3.5-6.3 Di II VC HLD B028`.
  - `MetadataReaderTest.noLensNoEntry`: JPEG aus `TestFiles.image` → Ergebnis leer.
  - `MediaFileTest.setLensKeepsPendingChanges`, `MediaFileTest.replaceOriginalKeepsTheLens`.
  - `GeoTaggerLensUiTest.lensIsFilledInTheBackground`: Ordner mit einer Kopie von `IMG_6046.CR2`, in der `ExifIFD:LensModel` gelöscht ist (`-ExifIFD:LensModel=`), sonst `Assumptions` → nach `lensRunIdle()` zeigt `InfoColumns.text("lensColumn", file)` den Tamron-Namen; die Statuszeile `Lens names read: 1 of 1 files`.
  - `GeoTaggerLensUiTest.folderChangeDropsTheLensRun`: wie oben, aber direkt nach dem Laden einen anderen Ordner laden → keine Datei des neuen Ordners hat einen Objektivnamen; die Statuszeile zeigt die Dateizahl des neuen Ordners.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerLensUiTest` grün.
- [ ] **Step 5: Commit** `"Lens names from the maker notes in the background where nothing else has one"`
- Falls Task 3 unerwartet groß wird (z. B. Konflikte mit `busy` oder dem Speichern): ins Ledger als Ruling, zurückstellen und mit Task 4 weitermachen (Nutzerentscheidung).

---

### Task 4: Spalten – Rundung und Testlücken (Plan 10)

**Files:**
- Modify: `edit/InfoText.java`
- Test: `InfoTextTest`, `GeoTaggerColumnsUiTest`, `MetadataReaderTest`

- [ ] **Step 1: Fehlschlagende Tests:**
  - `InfoTextTest`:
    - `apertureBelowOneWithTwoDecimals`: 0.95 → `f/0.95`;
    - `fileSizeSwitchesUnitAt1024`: 1 048 000 → `1.0 MB`; 1 073 000 000 → `1.00 GB`.
  - `GeoTaggerColumnsUiTest`:
    - `fileAndImageSizeSortByValue`: drei Dateien unterschiedlicher Größe (`TestFiles.image` plus ein großer `-ThumbnailImage`-Block, oder Bilder mit unterschiedlichen Maßen) → Sortierung nach Wert;
    - `cellsShowTheText`: Spalte `isoColumn` sichtbar schalten, Zeile von a.jpg über `lookup(".table-row-cell")` → die Zelle zeigt `1600`.
  - `MetadataReaderTest.sidecarCameraDataFillOnlyGaps`: AVI mit `.xmp` (`XMP-exifEX:LensModel=Lens X`, `XMP-xmp:Rating=3`) → `lens()` `Lens X`, `rating()` 3 (Regel aus „Zur Prüfung“ 4).
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerColumnsUiTest` grün. Tests, die ohne Änderung grün sind, sind reine Lückenschlüsse; ihren Nachweis liefert je ein Mutations-Check (z. B. Comparator von `fileSizeColumn` auf Text).
- [ ] **Step 5: Commit** `"Columns: aperture below 1, unit switch at 1024, missing tests"`

---

### Task 5: Zwischenablage, Popup, Kontextmenü (Plan 9)

**Files:**
- Modify: `edit/ClipboardText.java`, `edit/NearbyFiles.java`, `main/GeoTagger.java`, `main/MapPane.java`
- Test: `ClipboardTextTest`, `NearbyFilesTest`, `GeoTaggerContextMenuUiTest`, `GeoTaggerMapMenuUiTest`

**Interfaces:**
- **`ClipboardText.parse`:**
  - entfernt vorne ein BOM (`﻿`);
  - behandelt ` `, ` `, ` ` wie Leerzeichen.
- **Meldung beim Einfügen (9):** `static String ClipboardText.problem(String text)` liefert den Grund, warum `parse` leer ist:
  - `the clipboard has no coordinates`;
  - `the image data block has an invalid value: <Label>` (z. B. `Altitude`).
  - Der Controller zeigt `Nothing to paste - ` + `problem(text)`.
- **`NearbyFiles.label`:** `Same position`, `≤ 10 m` … `≤ 1000 m`.
- **Popup aktuell (8):**
  - `MapPane` merkt sich die Datei des offenen Popups.
  - `void refreshPopup()` baut es neu, wenn es offen ist und die Datei noch Koordinaten hat; ohne Koordinaten schließt es.
  - Der Controller ruft es nach jeder Änderung von Werten auf: nach `perform`, Undo, Redo, nach dem Speichern und dem Ziehen eines Markers.
- **Kontextmenü per Tastatur (11):** Ein `ContextMenuEvent` der Tabelle mit `isKeyboardTrigger()` öffnet `fileMenuFor(<fokussierte Datei>)` an der fokussierten Zeile, ohne fokussierte Datei nichts.
- **Testlücken (13):**
  - `popupOpensForAClusteredFile` prüft vorher `geoCluster.getVisibleParent(marker) !== marker`, also dass der Marker wirklich geclustert ist.
  - `GeoTaggerContextMenuUiTest` sichert und stellt alle Inhaltsarten der Zwischenablage wieder her (`getContentTypes`).
  - `find()` wirft `AssertionError("No menu item …")` statt `null`.

- [ ] **Step 1: Fehlschlagende Tests:**
  - `ClipboardTextTest`:
    - `invisibleCharactersFromWebPages`;
    - `problemNamesTheInvalidValue` (Block mit `Altitude: hoch` → `… invalid value: Altitude`).
  - `NearbyFilesTest.labels` mit `≤`.
  - `GeoTaggerContextMenuUiTest`:
    - `pasteOfABlockWithAnInvalidValueSaysWhich`;
    - `keyboardOpensTheContextMenu` (`ContextMenuEvent` mit Keyboard-Trigger auf der Tabelle → Menü zeigt, `copyCoordinatesItem` gehört zur fokussierten Datei).
  - `GeoTaggerMapMenuUiTest.popupShowsTheNewValues`: Popup von a.jpg offen, dann Stadt „Bozen“ eingefügt → Popup-Text enthält „Bozen“; b.jpg verschoben (`setPosition` wie beim Ziehen) → Popup zeigt weiter a.jpg.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerContextMenuUiTest --tests tf.geotagger.main.GeoTaggerMapMenuUiTest` grün.
- [ ] **Step 5: Commit** `"Paste: invisible characters, clear message; popup stays current; keyboard context menu; ≤ labels"`

---

### Task 6: Höhe, Ort, Speichern (Plan 8)

**Files:**
- Modify: `main/EsaMissingTiles.java` (→ zusätzlich SRTM3), `main/GeoTagger.java`, `enrich/PlaceChoices.java`, `main/PlaceChoiceDialog.java`
- Test: `EsaMissingTilesTest`, `PlaceChoicesTest`, `GeoTaggerAltitudeUiTest`, `GeoTaggerEditUiTest`

**Interfaces:**
- **Meer-Kachel (14):**
  - `EsaMissingTiles` merkt Kacheln je Quelle (`SRTM1` = ESA, `SRTM3` = viewfinderpanoramas) für 30 Tage, im selben Format der Einstellung, aber mit eigenem Schlüssel für SRTM3.
  - Fehlt eine Kachel nach dem SRTM3-Download (`result.missing()`), wird sie gemerkt.
  - Gemerkte SRTM3-Kacheln werden weder angeboten noch geladen. Die Dateien bekommen ihre Höhe über openrouteservice, falls eingestellt.
- **„Use for all“ (16):**
  - `PlaceChoices.forOtherGroup(Place chosen, Place selected, List<NearbyPlace> candidates)`: Verglichen werden Stadt, Region und Ländercode von `selected`, also dem in der Liste gewählten, unbearbeiteten Ort, ohne Groß-/Kleinschreibung. Übernommen werden die bearbeiteten Werte aus `chosen`.
  - `PlaceChoiceDialog.Choice` trägt dafür auch `selected`.
- **Testlücken (17):**
  - Speichern scheitert (der Writer wirft) → Statuszeile `Saving failed`, Änderungen bleiben, nach „Include subfolders“ springt das Häkchen zurück;
  - ExifTool unbrauchbar (`writer == null`) → Meldung „Nothing saved“, Änderungen bleiben.
  - Den Einstiegspunkt für einen werfenden Writer wählt die Umsetzung, z. B. einen package-private Setter wie `setDesktopActions`; Dialoge werden wie in Plan 8 über `asyncFx` bestätigt.

- [ ] **Step 1: Fehlschlagende Tests:**
  - `EsaMissingTilesTest.srtm3TilesAreRememberedSeparately`;
  - `GeoTaggerAltitudeUiTest.seaTileIsNotDownloadedAgain`: Fake-Downloader liefert die Kachel im SRTM3-Lauf nicht → ein zweites „Find altitude“ in einer neuen Sitzung (`EsaMissingTiles` aus den Einstellungen) startet keinen Download;
  - `PlaceChoicesTest.editedRegionStillMatchesOtherGroups`, `PlaceChoicesTest.matchingIgnoresCase`;
  - `GeoTaggerEditUiTest.failedSaveKeepsTheChanges`, `GeoTaggerEditUiTest.saveWithoutExifToolKeepsTheChanges`.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerAltitudeUiTest --tests tf.geotagger.main.GeoTaggerEditUiTest --tests tf.geotagger.main.GeoTaggerPlaceUiTest` grün.
- [ ] **Step 5: Commit** `"Sea tiles remembered, Use for all after editing, tests for failed saves"`

---

### Task 7: Spec, README, Suite

- [ ] **Step 1: Spec:**
  - „Schreibregeln“ / „Nur gelesen“: `.xmp` aller Dateien (Namen, Regeln, Übernahme als Änderung) und das Objektiv aus den Herstellerdaten;
  - „Hauptfenster“: `≤`-Beschriftungen, Popup aktuell, Kontextmenü per Tastatur;
  - Höhe: gemerkte SRTM3-Lücken;
  - Ortsauswahl: „Use for all“ vergleicht den gewählten Ort.
- [ ] **Step 2: README:** ExifToolHelper (`readJson` ohne `-n`), GeoTagger (`.xmp`, Objektiv).
- [ ] **Step 3:** `.\gradlew.bat build uiTest` in GeoTagger → alles grün.
- [ ] **Step 4: Commit** `"Spec and README of plan 11"`
- [ ] **Step 5: Manuell prüfen (Nutzer):**
  1. Einen Ordner mit Lightroom- oder darktable-`.xmp` laden (Kopie!): Werte aus der `.xmp` sind orange, die Statuszeile meldet sie, Ctrl+Z nimmt sie zurück, „Save“ schreibt sie.
  2. Bewertungen aus Lightroom erscheinen in der Spalte „Rating“.
  3. Ein Ordner mit Dateien ohne Objektiv in EXIF: Die Statuszeile zeigt `Reading lens names …`, danach ist die Spalte gefüllt; das Laden selbst ist nicht langsamer.
  4. Koordinaten aus einer Webseite einfügen.
  5. Shift+F10 bzw. Menütaste in der Liste öffnet das Kontextmenü.
  6. Popup offen, Marker ziehen: Das Popup zeigt die neue Position.
  7. Choose place: Region bearbeiten, „Use for all“ → andere Gruppen derselben Stadt bekommen die bearbeitete Region.
