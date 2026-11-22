# GeoTagger Plan 10: Zusätzliche Spalten – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Der zweite Teil der UI-Vorschläge vom 22.11.2026:
- zusätzliche, wählbare Spalten in der Dateiliste in drei Gruppen:
  - **Kamera & Objektiv:** Hersteller, Modell, Objektiv;
  - **Belichtung:** Blende, Belichtungszeit, ISO, Brennweite, Brennweite (35 mm);
  - **Datei & Bild:** Dateigröße, Dateidatum, Bildgröße, Bewertung;
- Kamera- und Belichtungsdaten im Bildinfo-Popup der Karte.

**Nutzerentscheidungen (22.11.2026):**
- Eine **ausgesuchte Liste** von Spalten, nicht jedes Tag als mögliche Spalte („gezielt mögliche Infos aussuchen“).
- Die Gruppen Kamera & Objektiv, Belichtung, Datei & Bild; keine GPS-Extras.
- Das Popup bekommt die Kamera- und Belichtungsdaten (Plan 9, Punkt 3 „Zur Prüfung“).

**Architecture:**
- **`model`:** Der neue Record `PhotoInfo` hält die nur gelesenen Kamera-, Belichtungs- und Bilddaten. `Snapshot` trägt ihn, `MediaFile.info()` liefert ihn. Die Werte sind nicht editierbar und haben keine ausstehenden Änderungen.
- **`metadata`:** `ReadTag` fordert die zusätzlichen Tags an, `MetadataParser.photoInfo` baut den `PhotoInfo`. Gelesen wird weiter mit `-fast2`. Nachgemessen am 22.11.2026 an den eigenen Beispielen (CR2, MOV, Pixel-JPG): alle Werte kommen ohne Maker Notes an.
- **`edit`:** `InfoText` formatiert die Werte für Spalten und Popup, ohne UI testbar.
- **`main`:** `InfoColumns` baut die zwölf Spalten. Sie werden im Code angelegt, nicht in der FXML: Spalten-ID, Kopf, Text und Sortierwert stehen an einer Stelle. Der Controller hängt sie an die Tabelle und ergänzt das Popup.

**Tech Stack:** wie bisher.

**Spec:** [2026-11-03-geotagger-design.md](../specs/2026-11-03-geotagger-design.md). Vorgänger: [Plan 9](2026-11-22-plan-9-menues-zwischenablage-karte.md).

## Global Constraints

- Alle Global Constraints der Pläne 5–9 gelten weiter:
  - Lizenzkopf in jeder `.java`-Datei;
  - Javadoc vollständig;
  - keine Compiler-Warnungen, auch in Tests;
  - kein Netz in Tests;
  - UI-Tests gezielt per `--tests`, die gesamte Suite vor und nach dem Abschluss-Review; nie `build` zusammen mit `--tests`;
  - Arbeit direkt auf `master`, Pushes macht der Nutzer;
  - UI-Tests drücken Knöpfe und Menüpunkte mit `fire()` statt Robot-Klick.
- Nur GeoTagger ändert sich. GeoHelper und JavaHelper bleiben unverändert.
- Texte der UI auf Englisch wie bisher; Zahlen mit Punkt als Dezimaltrenner (`Locale.ROOT`).
- Die privaten Beispieldateien (`src/test/resources/samples`) sind nicht im Repo. Tests mit ihnen nutzen `Assumptions.assumeTrue(Files.isRegularFile(sample))` wie `MetadataReaderTest.canonSampleHasItsCameraZone`.

## Zur Prüfung durch den Nutzer

Diese Punkte hat der Plan selbst entschieden:
1. **Die neuen Spalten sind anfangs ausgeblendet.** Du blendest sie über den Menüknopf im Tabellenkopf ein. Sie werden wie die bisherigen Spalten gemerkt (Sichtbarkeit, Breite, Reihenfolge).
2. **Brennweite und Brennweite (35 mm) sind zwei Spalten.** Im Popup stehen sie in einer Zeile: `400 mm (35 mm: 631 mm)`.
3. **Die 35-mm-Brennweite** kommt aus EXIF `FocalLengthIn35mmFormat`, wenn sie da ist (Pixel: 24 mm). Sonst wird sie aus dem Crop-Faktor berechnet (EOS 70D mit 400 mm: 631 mm). Ohne bekannten Crop-Faktor bleibt das Feld leer, statt die echte Brennweite zu wiederholen.
4. **Das Dateidatum ist das Änderungsdatum** der Datei, wie im Explorer, nicht das Erstellungsdatum.
5. **Bewertung:** 1–5 als Sterne (`★★★`), −1 als „Rejected“, 0 und fehlend leer. Bei Sidecar-Formaten gilt die Bewertung aus der `.xmp`.
6. **Formate:**
   - Belichtungszeit `1/3200 s`, ab 0,3 s als Dezimalzahl (`0.3 s`, `2 s`);
   - Blende `f/7.1`;
   - Dateigröße 1024-basiert wie der Explorer (`26.0 MB`);
   - Bildgröße `5472 × 3648`.
7. **Deine gespeicherten Spalten-Einstellungen bleiben erhalten.** `TableViewPreferences` (JavaHelper) speichert Breite und Sichtbarkeit nach Position. Neue Spalten hätten bei einer umsortierten Tabelle die Breiten verschoben. Deshalb werden Einstellungen aus der Zeit vor Plan 10 zuerst auf die zehn bisherigen Spalten angewendet; erst danach kommen die neuen dazu.
8. **Nicht dabei:** die Dauer von Videos und GPS-Extras wie Richtung oder Geschwindigkeit.

## Review Focus

1. **Gespeicherte Spalten-Einstellungen von vor Plan 10:** Eine umsortierte Tabelle mit geänderten Breiten muss nach dem Update genauso aussehen; die neuen Spalten stehen ausgeblendet am Ende. → `GeoTaggerColumnSettingsUiTest.oldColumnSettingsSurvive` (Task 3)
2. **Videos mit Platzhalterwerten:** Die Canon-MOV liefert `FNumber: undef`, `ExposureTime: undef` und `ISO: 0`. Daraus werden leere Zellen, nicht `f/0` oder `ISO 0`. → `MetadataParserTest.placeholderExposureValuesAreEmpty` (Task 1)
3. **Sortieren nach Wert, nicht nach Text:** ISO 200 vor 1600, 900 KB vor 26.0 MB, 1/3200 s vor 1/60 s, leere Zellen zuerst. → `GeoTaggerColumnsUiTest.columnsSortByValue` (Task 3)
4. **35 mm ohne Crop-Faktor:** Kennt ExifTool den Crop-Faktor nicht, bleibt die Spalte leer. → `MetadataParserTest.focalLength35NeedsACropFactor` (Task 1)
5. **Sidecar-Formate:** Die Bewertung aus der `.xmp` gilt, die Kameradaten kommen aus der Datei selbst. → `MetadataReaderTest.sidecarRatingWins` (Task 1)

---

### Task 1: Kameradaten lesen

**Files:**
- Create: `model/PhotoInfo.java`
- Modify: `model/Snapshot.java`, `model/MediaFile.java`, `metadata/ReadTag.java`, `metadata/MetadataParser.java`, `metadata/MetadataReader.java`
- Test: `MetadataParserTest`, `MetadataReaderTest`

**Interfaces (Produces):**
- **`public record PhotoInfo(String make, String model, String lens, Double aperture, Double exposureTime, Integer iso, Double focalLength, Double focalLength35, Integer width, Integer height, Integer rating, Long fileSize)`:**
  - jedes Feld darf `null` sein;
  - `public static final PhotoInfo NONE` (alles `null`);
  - `public PhotoInfo withRating(Integer rating)`.
- **`Snapshot`** bekommt die vierte Komponente `PhotoInfo info`; `null` wird zu `PhotoInfo.NONE`. Der bisherige Konstruktor `Snapshot(CaptureTime, FileTime, Map<Field, Object>)` bleibt und setzt `PhotoInfo.NONE`, damit bestehende Aufrufe und Tests unverändert bleiben.
- **`MediaFile.info()`** liefert `original().info()`.
- **Neue `ReadTag`-Konstanten** (Schlüssel wie bei `-G1`), Vorrang von links nach rechts:

  | Wert | Tags |
  |---|---|
  | make | `IFD0:Make`, `Keys:Make`, `UserData:Make` |
  | model | `IFD0:Model`, `Keys:Model`, `UserData:Model` |
  | lens | `ExifIFD:LensModel`, `XMP-exifEX:LensModel` |
  | aperture | `ExifIFD:FNumber` |
  | exposureTime | `ExifIFD:ExposureTime` (Sekunden) |
  | iso | `ExifIFD:ISO` |
  | focalLength | `ExifIFD:FocalLength` |
  | focalLength35 | `ExifIFD:FocalLengthIn35mmFormat`, sonst `Composite:FocalLength35efl`, aber nur wenn `Composite:ScaleFactor35efl` da ist |
  | width, height | `Composite:ImageSize` (`"5472 3648"` mit `-n`; auch `"5472x3648"` lesen) |
  | rating | `XMP-xmp:Rating`, `IFD0:Rating` |
  | fileSize | `System:FileSize` (Bytes mit `-n`) |

  `Composite:LensID` wird bewusst nicht gelesen: Ohne `-fast2` liefert es mit `-n` eine Nummer statt des Namens.
- **`static PhotoInfo MetadataParser.photoInfo(Map<String, Object> entry)`:**
  - Zahlen, die keine sind (`"undef"`), und Werte ≤ 0 bei Blende, Belichtungszeit, ISO und Brennweiten werden `null`.
  - Die Bewertung bleibt, wie sie ist (−1 … 5), auch 0.
- **`MetadataReader.readChunk`** baut den Snapshot mit `photoInfo(entry)`. Bei `FormatProfile.SIDECAR` ersetzt eine Bewertung aus der `.xmp` die der Datei (`withRating`); alles andere kommt aus der Datei.

- [ ] **Step 1: Fehlschlagende Tests:**
  - `MetadataParserTest`:
    - `photoInfoFromExifTags`: Eintrag mit `IFD0:Make` `Canon`, `IFD0:Model` `Canon EOS 70D`, `ExifIFD:LensModel`, `ExifIFD:FNumber` 7.1, `ExifIFD:ExposureTime` 0.0003125, `ExifIFD:ISO` 3200, `ExifIFD:FocalLength` 400, `Composite:FocalLength35efl` 630.73, `Composite:ScaleFactor35efl` 1.577, `Composite:ImageSize` `"5472 3648"`, `XMP-xmp:Rating` 3, `System:FileSize` 27257347 → alle zwölf Werte.
    - `videoMakeAndModelFromKeys`: nur `Keys:Make` / `Keys:Model` → make und model gesetzt.
    - `placeholderExposureValuesAreEmpty`: `FNumber` `"undef"`, `ExposureTime` `"undef"`, `ISO` 0 → `null`, `null`, `null`.
    - `focalLength35NeedsACropFactor`: `Composite:FocalLength35efl` ohne `Composite:ScaleFactor35efl` → `null`; `ExifIFD:FocalLengthIn35mmFormat` 24 hat Vorrang vor dem berechneten Wert.
    - `imageSizeInBothForms`: `"1920 1080"` und `"1920x1080"` → 1920 / 1080.
  - `MetadataReaderTest`:
    - `readsCameraData`: JPEG aus `TestFiles.image`, ExifTool schreibt `-IFD0:Make=Canon`, `-IFD0:Model=Canon EOS 70D`, `-ExifIFD:FNumber#=7.1`, `-ExifIFD:ExposureTime#=0.0003125`, `-ExifIFD:ISO#=1600`, `-ExifIFD:FocalLength#=50`, `-XMP-xmp:Rating=4` → diese Werte; `fileSize` = `Files.size`; `width` und `height` nicht `null`.
    - `sidecarRatingWins`: Sidecar-Datei mit `.xmp` (`XMP-xmp:Rating=5`) → `info().rating()` 5 (Aufbau wie `sidecarValuesOverlayTheMediaFile`).
    - `readsTheCameraDataOfTheSamples` (mit `Assumptions`):
      - `IMG_6046.CR2`: Canon / Canon EOS 70D / `TAMRON 18-400mm F/3.5-6.3 Di II VC HLD B028`, f 7.1, 0.0003125 s, ISO 3200, 400 mm, 35 mm ≈ 630.7 (± 0.5), 5472 × 3648;
      - `MVI_5881.MOV`: Canon EOS 70D, Blende / Zeit / ISO `null`, 37 mm, 1920 × 1080.
- [ ] **Step 2: Rot:** `.\gradlew.bat build` → Kompilierfehler (`PhotoInfo` fehlt), danach die neuen Tests rot.
- [ ] **Step 3: Umsetzen** wie oben.
- [ ] **Step 4: Grün:** `.\gradlew.bat build` → alle Unit-Tests grün.
- [ ] **Step 5: Commit** `"Read camera, exposure and image data with the other tags"`

---

### Task 2: Texte für die neuen Werte

**Files:**
- Create: `edit/InfoText.java`
- Test: `InfoTextTest`

**Interfaces (Produces):** `final class InfoText`; jede Methode liefert für `null` den leeren Text `""`:
- `static String camera(String make, String model)`:
  - beginnt das Modell mit dem Hersteller (ohne Groß-/Kleinschreibung), nur das Modell: `Canon` + `Canon EOS 70D` → `Canon EOS 70D`;
  - sonst beides mit Leerzeichen: `Google` + `Pixel 11 Pro` → `Google Pixel 11 Pro`;
  - fehlende Teile werden weggelassen.
- `static String aperture(Double)`: `f/7.1`, `f/8`, `f/1.7` (für 1.68) – eine Nachkommastelle, `.0` entfällt.
- `static String exposureTime(Double seconds)`:
  - Ist `1/seconds ≥ 3.5`, gilt `1/<gerundet> s`: 0.0003125 → `1/3200 s`, 0.25 → `1/4 s`, 0.00098 → `1/1020 s`.
  - Sonst eine Nachkommastelle, `.0` entfällt: 0.3 → `0.3 s`, 2 → `2 s`.
- `static String iso(Integer)`: `3200`.
- `static String focalLength(Double mm)`: ab 10 mm ganzzahlig (`400 mm`, 630.73 → `631 mm`), darunter eine Nachkommastelle ohne `.0` (`6.9 mm`).
- `static String imageSize(Integer width, Integer height)`: `5472 × 3648`; fehlt eines, `""`.
- `static String fileSize(Long bytes)`: 1024-basiert:
  - unter 1 KB `512 B`;
  - unter 1 MB ganzzahlig `900 KB`;
  - unter 1 GB eine Nachkommastelle `26.0 MB`;
  - darüber zwei Nachkommastellen `1.25 GB`.
- `static String fileDate(FileTime time, ZoneId zone)`: `yyyy-MM-dd HH:mm:ss` wie die Aufnahmezeit.
- `static String rating(Integer)`: 1–5 → so viele `★`; −1 → `Rejected`; sonst `""`.
- `static String exposure(PhotoInfo)` für das Popup: Zeit, Blende, `ISO <n>`, leere Teile weggelassen, mit `", "` getrennt: `1/3200 s, f/7.1, ISO 3200`.
- `static String focalLengths(PhotoInfo)` für das Popup: `400 mm (35 mm: 631 mm)`, ohne 35-mm-Wert nur `400 mm`, ohne Brennweite `""`.

- [ ] **Step 1: Fehlschlagende Tests** `InfoTextTest`: je Methode ein Test mit den Beispielen oben, dazu `nullGivesEmptyText` für alle Methoden.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build` grün.
- [ ] **Step 5: Commit** `"Texts for camera, exposure and file values"`

---

### Task 3: Die Spalten

**Files:**
- Create: `main/InfoColumns.java`
- Modify: `main/GeoTagger.java` (`initTable`, Laden der Tabellen-Einstellungen)
- Test: `GeoTaggerColumnsUiTest`, `GeoTaggerColumnSettingsUiTest` (beide neu)

**Interfaces:**
- Consumes: `MediaFile.info()` (Task 1), `InfoText` (Task 2), `MediaFile.original().lastModified()`.
- Produces:
  - **`final class InfoColumns`** mit `static List<TableColumn<MediaFile, MediaFile>> create()`:
    - Der Zellwert ist die Datei selbst. Der Text kommt aus `InfoText`.
    - Der Comparator vergleicht den Wert, leere Zellen zuerst (`Comparator.nullsFirst`).
    - Alle Spalten sind anfangs unsichtbar.
  - Die zwölf Spalten in dieser Reihenfolge:

    | ID | Kopf | Breite | Text | Sortiert nach |
    |---|---|---|---|---|
    | `makeColumn` | Make | 80 | make | Text |
    | `modelColumn` | Model | 120 | model | Text |
    | `lensColumn` | Lens | 180 | lens | Text |
    | `apertureColumn` | Aperture | 70 | `aperture` | aperture |
    | `exposureTimeColumn` | Exposure time | 90 | `exposureTime` | exposureTime |
    | `isoColumn` | ISO | 60 | `iso` | iso |
    | `focalLengthColumn` | Focal length | 80 | `focalLength` | focalLength |
    | `focalLength35Column` | Focal length (35 mm) | 120 | `focalLength(focalLength35)` | focalLength35 |
    | `fileSizeColumn` | File size | 80 | `fileSize` | fileSize |
    | `fileDateColumn` | File date | 150 | `fileDate(…, ZoneId.systemDefault())` | lastModified |
    | `imageSizeColumn` | Image size | 100 | `imageSize` | width × height (Pixelzahl) |
    | `ratingColumn` | Rating | 70 | `rating` | rating |

  - **`GeoTagger`:**
    - hängt die Spalten in `initTable` hinter die zehn FXML-Spalten.
    - **Reihenfolge beim Laden der Einstellungen:** Fehlt im Store der Schlüssel `mediaTable2-ColumnOrder-10`, stammen die Einstellungen aus der Zeit vor Plan 10 (oder es gibt keine). Dann werden sie geladen, solange nur die zehn FXML-Spalten in der Tabelle sind, und die neuen Spalten erst danach angehängt. Sonst werden alle 22 Spalten angehängt und dann geladen.
    - Ein Kommentar erklärt das: `TableViewPreferences` setzt Breite und Sichtbarkeit nach Position.
    - `TABLE_PREFERENCES` bleibt `"mediaTable2"`.

- [ ] **Step 1: Fehlschlagende UI-Tests** (`GeoTaggerColumnsUiTest`; Dateien aus `TestFiles.image`, Werte mit ExifTool geschrieben wie in Task 1):
  - `infoColumnsAreHiddenAtFirst`: Die Tabelle hat 22 Spalten; die zwölf neuen IDs sind da und unsichtbar.
  - `infoColumnsShowTheValues`: eine Datei mit Canon EOS 70D, f/7.1, 1/3200 s, ISO 1600, 50 mm, Rating 4 → die Texte der Spalten sind `Canon`, `Canon EOS 70D`, `f/7.1`, `1/3200 s`, `1600`, `50 mm`, `★★★★`. Gelesen über die package-private `static String InfoColumns.text(String columnId, MediaFile file)`, die auch die Zellen benutzen.
  - `columnsSortByValue`: drei Dateien mit ISO 200, 1600 und ohne ISO → Sortierung nach `isoColumn` aufsteigend: ohne, 200, 1600 (als Text wäre 1600 vor 200). Ebenso `exposureTimeColumn` mit 1/3200 und 1/60: 1/3200 zuerst.
- [ ] **Step 1b: Fehlschlagender UI-Test** in einer eigenen Klasse `GeoTaggerColumnSettingsUiTest`, weil die Einstellungen vor dem Start im Store stehen müssen:
  - `oldColumnSettingsSurvive`:
    - `@Start` schreibt nach `UiTestSupport.preparePreferences` und vor `UiTestSupport.start` Einstellungen wie vor Plan 10 in `GeoTaggerPreferences.store()`: `mediaTable2-ColumnOrder-0..9` mit vertauschten `cityColumn` und `countryColumn`, `mediaTable2-ColumnWidth-0..9` mit 111 für die Stadt-Spalte, `mediaTable2-ColumnVisibility-0..9` mit `timeOffsetColumn` unsichtbar.
    - Nach dem Start steht `cityColumn` vor `countryColumn`, hat Breite 111, `timeOffsetColumn` ist unsichtbar, und die zwölf neuen Spalten stehen unsichtbar am Ende.
    - `@Stop` entfernt nach `manager.stop()` alle Schlüssel `mediaTable2-*`, damit andere UI-Tests sie nicht sehen; `stop()` speichert die Tabelle nämlich wieder.
- [ ] **Step 2: Rot:** `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerColumnsUiTest --tests tf.geotagger.main.GeoTaggerColumnSettingsUiTest` → rot.
- [ ] **Step 3: Umsetzen** wie oben, zuerst die Spalten ohne die besondere Lade-Reihenfolge.
- [ ] **Step 4: Grün:** dieselben Befehle → grün. `oldColumnSettingsSurvive` muss vor der Lade-Reihenfolge rot gewesen sein (die Spalten einfach vor dem Laden angehängt). Erst die Lade-Reihenfolge macht ihn grün.
- [ ] **Step 5: Commit** `"File list: optional columns for camera, exposure and file"`

---

### Task 4: Popup, Spec, README, Suite

**Files:**
- Modify: `main/GeoTagger.java` (`imagePopup`), Spec, `README.md`
- Test: `GeoTaggerMapMenuUiTest`

**Interfaces:** Das Popup bekommt nach „Place“ die Zeilen „Camera“ (`InfoText.camera`), „Lens“, „Exposure“ (`InfoText.exposure`) und „Focal length“ (`InfoText.focalLengths`). Leere Zeilen entfallen wie bisher (`addRow`).

- [ ] **Step 1: Fehlschlagender UI-Test** `GeoTaggerMapMenuUiTest.popupShowsCameraAndExposure`:
  - a.jpg mit Koordinaten sowie Canon / Canon EOS 70D, f/7.1, 1/3200 s, ISO 1600, 50 mm;
  - „Show image info“ → der Popup-Text (`popupText()`) enthält `Canon EOS 70D`, `1/3200 s, f/7.1, ISO 1600` und `50 mm`, aber nicht `Canon Canon`.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerMapMenuUiTest` grün.
- [ ] **Step 5: Spec:**
  - „Hauptfenster“: die wählbaren Spalten (Gruppen, anfangs ausgeblendet, Formate) und die neuen Popup-Zeilen;
  - „Metadaten“: ein Absatz „Nur gelesen“ mit den Tags aus Task 1 und dem Hinweis, dass sie mit `-fast2` ankommen.
- [ ] **Step 6: README:** die Spalten kurz.
- [ ] **Step 7:** `.\gradlew.bat build uiTest` → alles grün.
- [ ] **Step 8: Commit** `"Image info popup with camera and exposure; spec and README of plan 10"`
- [ ] **Step 9: Manuell prüfen (Nutzer):**
  1. Starten: Die Tabelle sieht aus wie vorher (Reihenfolge, Breiten, ausgeblendete Spalten).
  2. Menüknopf im Tabellenkopf → die neuen Spalten einblenden: Werte für CR2, Pixel-JPG und MOV plausibel; MOV ohne Blende, Zeit und ISO.
  3. Nach ISO, Belichtungszeit und Dateigröße sortieren: nach Wert, leere Zellen zuerst.
  4. Neu starten: Die eingeblendeten Spalten sind noch da.
  5. Den Testordner (1150 Dateien) laden: ungefähr so schnell wie vorher.
  6. „Show image info“ auf der Karte: Kamera, Objektiv, Belichtung, Brennweite.
