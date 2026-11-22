# GeoTagger Plan 9: Kontextmenüs, Zwischenablage und Karte – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Die UI-Vorschläge des Nutzers aus dem GeoSetter-Rundgang vom 22.11.2026, außer den zusätzlichen Spalten (die kommen in Plan 10):
- Koordinatenanzeige auf der Karte wie in GPXEditor („Mouse: … | …“, „Center: … | …“);
- Kontextmenü auf der Dateiliste: Koordinaten kopieren, Bilddaten kopieren, Daten aus der Zwischenablage übernehmen, Auswahl umkehren, im Explorer anzeigen, mit Standardanwendung öffnen, Auswahl im Umkreis;
- Kontextmenü auf der Karte: auf alle Positionen zoomen, auf die Auswahl zoomen, Bildinfo anzeigen, Auswahl im Umkreis;
- Bildinfo als Popup am Marker wie GeoSetter, mit den Links „Copy image data“ und „Select nearby: same position, < 10 m … < 1000 m“.

**Nutzerentscheidungen (22.11.2026):**
- „Bilddaten kopieren“ kopiert **alle Tags** wie der Tab „Image info“; „übernehmen“ setzt daraus nur die Geo-Felder.
- Bildinfo als **Popup wie GeoSetter**.
- **Zwei Pläne:** Plan 9 hier, Plan 10 die Spalten (Kamera & Objektiv, Belichtung, Datei & Bild).

**Architecture:**
- **GeoHelper `tf.geo`:** `LatLon.distanceTo`.
- **GeoHelper `tf.geo.map`:**
  - Koordinatenanzeige in `GeoMap.js`;
  - Popup-API: `MapPopup`, `LeafletMapView.showPopup` / `closePopup`, `MapListener.popupLinkClicked`.
- **GeoTagger `edit`:** `ClipboardText` (Texte bauen und lesen), `NearbyFiles` (Auswahl im Umkreis) – ohne UI testbar.
- **GeoTagger `main`:** Kontextmenü der Dateiliste im Controller, Kartenmenü und Popup in `MapPane`.

**Tech Stack:** wie bisher; Zwischenablage über `javafx.scene.input.Clipboard`, „Öffnen“ über `HostServices.showDocument`, Explorer über `explorer.exe /select,<Pfad>`.

**Spec:** [2026-11-03-geotagger-design.md](../specs/2026-11-03-geotagger-design.md). Vorgänger: [Plan 8](2026-11-21-plan-8-minors.md).

## Global Constraints

- Alle Global Constraints der Pläne 5–8 gelten weiter:
  - Lizenzkopf in jeder `.java`-Datei;
  - Javadoc vollständig;
  - keine Compiler-Warnungen, auch in Tests;
  - kein Netz in Tests;
  - UI-Tests gezielt per `--tests`, die gesamte Suite vor und nach dem Abschluss-Review; nie `build` zusammen mit `--tests`;
  - Arbeit direkt auf `master`, Pushes macht der Nutzer;
  - UI-Tests drücken Knöpfe und Menüpunkte mit `fire()` statt Robot-Klick.
- **GeoHelper zuerst** (Task 1), `gradlew build` installiert nach mavenLocal; danach GeoTagger.
- **Tests starten nichts nach außen:** Explorer und Standardanwendung werden in UI-Tests durch Fakes ersetzt (`setDesktopActions`). Die echte Zwischenablage darf in UI-Tests benutzt werden (sie wird vorher gesichert und danach wiederhergestellt).
- Texte der UI auf Englisch wie bisher; Koordinaten in der Zwischenablage mit Punkt als Dezimaltrenner (`Locale.ROOT`).

## Zur Prüfung durch den Nutzer

Diese Punkte hat der Plan selbst entschieden:
1. **Die Zeitzone wird nicht übernommen.** Sie gehört zur Kamera, nicht zum Ort. Übernommen werden Koordinaten, Höhe, Ländercode, Land, Region, Ort und Sublocation.
2. **Ungespeicherte Änderungen beim Kopieren:** Oben stehen die aktuellen GeoTagger-Werte, also mit ungespeicherten Änderungen. Darunter folgen alle Tags der Datei, wie sie gespeichert ist. Ohne diesen Block würde „übernehmen“ ungespeicherte Koordinaten nicht kennen.
3. **Das Popup zeigt zunächst die Geo-Werte:** Name, Aufnahmezeit, Koordinaten, Höhe, Ort. Kamera- und Belichtungsdaten kommen mit Plan 10, der diese Tags ohnehin beim Laden liest.
4. **Bezugspunkt für „Auswahl im Umkreis“:**
   - in der Dateiliste die angeklickte Datei;
   - im Popup dessen Datei;
   - im Kartenmenü die Stelle des Rechtsklicks.
   - Die Auswahl wird ersetzt, nicht erweitert. Ausgewählt wird unter den gelisteten Dateien, der Filter gilt also.
5. **Keine Tastenkürzel** für Kopieren und Einfügen. Ctrl+C und Ctrl+V bleiben frei, z. B. für Textfelder.

## Review Focus

1. **Dezimalkomma beim Einfügen:**
   - `45,535 9,233` (Leerzeichen dazwischen) wird gelesen;
   - `45,535, 9,233` ist mehrdeutig und wird abgelehnt, statt falsche Koordinaten zu setzen.
   → `ClipboardTextTest.decimalCommaOnlyWithoutCommaSeparator` (Task 2)
2. **Einfügen ohne Koordinaten im Block:** Bilddaten einer Datei ohne Koordinaten löschen beim Übernehmen keine Koordinaten. Der Text gilt als „nichts zu übernehmen“. → `ClipboardTextTest.blockWithoutCoordinatesGivesNothing` (Task 2)
3. **Popup für einen geclusterten Marker:** Es öffnet sich an der Position der Datei, auch wenn ihr Marker gerade in einem Cluster steckt. → `GeoTaggerMapMenuUiTest.popupOpensForAClusteredFile` (Task 4)
4. **Sonderzeichen im Popup:** Dateinamen wie `a&b <1>.jpg` erscheinen als Text, nicht als HTML. → `MapPopupTest.textIsEscaped` (Task 1)
5. **Entfernung über den 180. Längengrad:** 179.9999° und −179.9999° liegen nahe beieinander. → `LatLonTest.distanceAcrossTheAntimeridian` (Task 1)

---

### Task 1: GeoHelper – Entfernung, Koordinatenanzeige, Popup

**Files:**
- Modify: `tf/geo/LatLon.java`, `tf/geo/map/LeafletMapView.java`, `tf/geo/map/MapListener.java`, `tf/geo/map/MapCallback.java`, `resources/tf/geo/map/leaflet/GeoMap.js`
- Create: `tf/geo/map/MapPopup.java`
- Test: `LatLonTest`, `MapPopupTest` (neu)

**Interfaces (Produces):**
- `public double LatLon.distanceTo(LatLon other)`: Meter nach Haversine, Erdradius 6 371 008,8 m.
- **Koordinatenanzeige in `GeoMap.js`:**
  - ein `L.Control` oben links mit zwei Zeilen, `Mouse: 48.42556 | 11.21704` und `Center: 48.13743 | 11.57549` (5 Nachkommastellen);
  - „Mouse“ zeigt `Mouse: –`, solange die Maus nicht auf der Karte war, und wird bei `mousemove` aktualisiert;
  - „Center“ wird bei `move` aktualisiert;
  - `function geoCoordinatesText()` liefert den Text beider Zeilen, mit `\n` getrennt (für Tests).
- **`public record MapPopup(String title, List<Row> rows, List<LinkLine> linkLines)`:**
  - die Records `Row(String label, String value)`, `LinkLine(String label, List<Link> links)` und `Link(String id, String text)`;
  - `String html()` baut das HTML, alle Texte HTML-escaped;
  - Links sind `<a href="#" data-link="<id>">`.
- **`LeafletMapView`:**
  - `public void showPopup(String markerId, MapPopup popup)` öffnet das Popup an der Position des Markers, auch wenn er geclustert ist. Unbekannte Marker-ID: nichts.
  - `public void closePopup()`.
  - Ein Klick auf einen Link ruft `MapListener.popupLinkClicked(String markerId, String linkId)` auf, als Default-Methode ohne Wirkung.
  - Für Tests: `geoPopupOpen()` liefert `true`, solange ein Popup offen ist.

- [ ] **Step 1: Fehlschlagende Tests:**
  - `LatLonTest`:
    - `distanceIsHaversine`: München (48.137, 11.575) – Mailand (45.464, 9.190) ≈ 350 km ± 1 km;
    - `distanceAcrossTheAntimeridian`: (0, 179.9999) – (0, −179.9999) ≈ 22,3 m ± 0,5 m;
    - `samePositionIsZero`.
  - `MapPopupTest`:
    - `htmlHasTitleRowsAndLinks` (Titel, eine Zeile „Altitude: 46.5 m“, ein Link mit `data-link="radius-10"`);
    - `textIsEscaped` (`a&b <1>.jpg` → `a&amp;b &lt;1&gt;.jpg`, auch in Werten und Linktexten).
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build` in GeoHelper grün. Die JavaScript-Teile prüfen die GeoTagger-UI-Tests in Task 4 und 5.
- [ ] **Step 5: Commit** `"Map: coordinates of mouse and center, popups with links; LatLon.distanceTo"`

---

### Task 2: GeoTagger – Texte für die Zwischenablage, Auswahl im Umkreis

**Files:**
- Create: `edit/ClipboardText.java`, `edit/NearbyFiles.java`
- Test: `ClipboardTextTest`, `NearbyFilesTest`

**Interfaces (Produces):**
- **`final class ClipboardText`:**
  - `static String coordinates(double latitude, double longitude)` liefert z. B. `45.856203, 9.119572` (6 Nachkommastellen, wie Google Maps es einfügen kann).
  - `static String imageData(MediaFile file, Map<String, String> tags)`:
    ```
    GeoTagger
    Coordinates: 45.856203, 9.119572
    Altitude: 46.5
    Country code: IT
    Country: Italien
    State: Lombardei
    City: Torno
    Sublocation: 

    ExifTool (saved file)
    <Group:Tag>: <Wert>
    ...
    ```
    - Die Werte oben sind die aktuellen der Datei (`MediaFile`, also mit ungespeicherten Änderungen).
    - Leere Werte bleiben als leere Zeile `Name: ` stehen.
    - Höhe und Koordinaten ohne Einheit.
  - `static Optional<Map<Field, Object>> parse(String text)`:
    - **Block „GeoTagger“:** setzt alle 7 Felder (Koordinaten, Höhe, 5 Ortsfelder); ein leerer Wert setzt das Feld auf `null`. Ohne Koordinaten im Block: leer.
    - **Sonst reine Koordinaten:**
      - `45.535, 9.233`, `45.535 9.233`, `45.535;9.233`;
      - mit Dezimalkomma nur ohne Komma als Trenner (`45,535 9,233`, `45,535; 9,233`);
      - Grad mit Halbkugel wie in der Liste (`N45°51'22.33"; E9°7'10.46"`) und alles, was `FieldText.parse` für Breite/Länge kennt.
      - Ergebnis: nur `LATITUDE` und `LONGITUDE`.
    - Sonst leer.
- **`final class NearbyFiles`:**
  - `static final List<Double> RADII = List.of(1.0, 10.0, 50.0, 100.0, 500.0, 1000.0)`, wobei 1 m für „same position“ steht;
  - `static List<MediaFile> within(List<MediaFile> files, LatLon center, double meters)` liefert die Dateien mit Koordinaten innerhalb von `meters` (einschließlich), in ihrer Reihenfolge;
  - `static String label(double meters)` liefert `"Same position"` bzw. `"< 10 m"` … `"< 1000 m"`.

- [ ] **Step 1: Fehlschlagende Tests:**
  - `ClipboardTextTest`:
    - `coordinatesWithSixDecimals`;
    - `imageDataStartsWithTheCurrentValues`: Datei mit ausstehender Änderung der Stadt → Block zeigt die neue Stadt, danach `ExifTool (saved file)` und die Tags;
    - `blockGivesAllSevenFields` (Sublocation leer → `null`);
    - `blockWithoutCoordinatesGivesNothing`;
    - `plainCoordinatesInSeveralForms` (die drei Punkt-Formen und die DMS-Form der Liste);
    - `decimalCommaOnlyWithoutCommaSeparator`;
    - `otherTextGivesNothing` (`"Hallo"`, `""`, `"91, 10"`).
  - `NearbyFilesTest`:
    - `withinTheRadiusInTheirOrder` (Dateien in 5 m, 40 m und 2 km; Radius 50 → die ersten beiden);
    - `filesWithoutCoordinatesAreSkipped`;
    - `labels`.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build` grün.
- [ ] **Step 5: Commit** `"Clipboard texts and selection within a radius"`

---

### Task 3: GeoTagger – Kontextmenü der Dateiliste

**Files:**
- Modify: `main/GeoTagger.java` (Row-Factory der `mediaTable`, neue Aktionen)
- Test: `GeoTaggerContextMenuUiTest` (neu)

**Interfaces (Produces):**
- **Kontextmenü jeder Zeile**, ein `ContextMenu` mit diesen IDs:
  - `copyCoordinatesItem` – „Copy coordinates“: `ClipboardText.coordinates` der angeklickten Datei; deaktiviert ohne Koordinaten.
  - `copyImageDataItem` – „Copy image data“: liest die Tags der angeklickten Datei im Hintergrund mit dem ExifTool der Bildinfo und legt `ClipboardText.imageData` in die Zwischenablage; Statuszeile „Image data of <Name> copied“. Ohne nutzbares ExifTool: nur der Block „GeoTagger“, Statuszeile „… copied (without ExifTool tags)“.
  - `pasteDataItem` – „Paste data to n files“: `ClipboardText.parse` des Zwischenablage-Textes für die ausgewählten Dateien, ein Undo-Schritt „Paste“.
    - Ohne lesbaren Inhalt: Statuszeile „Nothing to paste - the clipboard has no coordinates“, kein Undo-Schritt.
    - Deaktiviert während `busy`.
  - `invertSelectionItem` – „Invert selection“: unter den gelisteten Dateien.
  - `showInExplorerItem` – „Show in Explorer“: `explorer.exe /select,<Pfad>`; nur unter Windows sichtbar.
  - `openFileItem` – „Open with default application“: `HostServices.showDocument(path.toUri().toString())`.
  - `selectNearbyMenu` – „Select nearby“ mit je einem Punkt `selectNearby<Meter>` (z. B. `selectNearby1`, `selectNearby50`) für `NearbyFiles.RADII`, bezogen auf die angeklickte Datei; deaktiviert ohne Koordinaten.
- „Angeklickte Datei“ ist die Datei der Zeile mit dem Rechtsklick. Ist sie nicht ausgewählt, wählt der Rechtsklick sie wie bisher in der TableView aus.
- `void setDesktopActions(Consumer<Path> showInExplorer, Consumer<Path> open)` (package-private) ersetzt die beiden Aktionen in Tests.

- [ ] **Step 1: Fehlschlagende UI-Tests** (`GeoTaggerContextMenuUiTest`):
  - Menüpunkte werden über ihre ID im `ContextMenu` der Zeile gesucht und mit `fire()` ausgelöst; die Zwischenablage wird in `@BeforeEach`/`@AfterEach` gesichert und wiederhergestellt.
  - `copyCoordinates`: a.jpg (46.5 / 11.5) → Zwischenablage `46.500000, 11.500000`.
  - `copyImageDataHasTheBlockAndTheTags`: Text beginnt mit `GeoTagger`, enthält `City: Meran` und eine Zeile mit `GPS:GPSLatitude`.
  - `pasteSetsTheFieldsAsOneUndoStep`: Zwischenablage `45.535, 9.233`, b.jpg und c.png ausgewählt → beide haben die Koordinaten; ein Undo macht beides rückgängig.
  - `pasteOfImageDataSetsThePlace`: kopierte Bilddaten von a.jpg auf b.jpg → Stadt „Meran“ und Koordinaten wie a.jpg.
  - `pasteWithoutCoordinatesChangesNothing`: Zwischenablage `Hallo` → Statuszeile wie oben, Undo deaktiviert.
  - `invertSelection`: a.jpg ausgewählt → danach b.jpg und c.png.
  - `selectNearby`: drei Dateien in 0 m, 30 m und 5 km Abstand von a.jpg → `selectNearby50` wählt die ersten beiden.
  - `desktopActionsGetThePath`: Fakes bekommen den Pfad der angeklickten Datei.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerContextMenuUiTest` grün.
- [ ] **Step 5: Commit** `"File list: context menu with clipboard, invert selection, explorer, open, select nearby"`

---

### Task 4: GeoTagger – Kartenmenü und Popup

**Files:**
- Modify: `main/MapPane.java`, `main/GeoTagger.java` (Handler verdrahten)
- Test: `GeoTaggerMapMenuUiTest` (neu)

**Interfaces (Produces):**
- **Kontextmenü der Karte**, zusätzlich zu `setPositionHere`:
  - `zoomToAllItem` – „Zoom to all files“: `fitToFiles` der gelisteten Dateien.
  - `zoomToSelectedItem` – „Zoom to selected files“; deaktiviert ohne Auswahl mit Koordinaten.
  - `showImageInfoItem` – „Show image info“: Popup für die ausgewählte Datei; nur bei genau einer ausgewählten Datei mit Koordinaten.
  - `selectNearbyMapMenu` mit `mapSelectNearby<Meter>` für `NearbyFiles.RADII`, bezogen auf die Stelle des Rechtsklicks.
- **Popup** (`MapPopup`):
  - Titel: Dateiname;
  - Zeilen „Capture time“, „Coordinates“ (wie in der Liste), „Altitude“, „Place“ (Ort / Sublocation, Region, Land – leere Teile weggelassen);
  - Linkzeilen: eine ohne Beschriftung mit `copy` („Copy image data“); „Select nearby:“ mit `radius-1` … `radius-1000` (Texte aus `NearbyFiles.label`).
  - `popupLinkClicked` ruft dieselben Aktionen wie das Kontextmenü der Dateiliste auf, bezogen auf die Datei des Popups.
- `MapPane`: `void setOnZoomToAll(Runnable)`, `void showPopup(MediaFile file, MapPopup popup)`, `void setOnPopupLink(BiConsumer<MediaFile, String> handler)`, `void setOnSelectNearby(BiConsumer<LatLon, Double> handler)`; für Tests package-private `void setContextPosition(LatLon position)` – die Stelle, die sonst der Rechtsklick setzt.

- [ ] **Step 1: Fehlschlagende UI-Tests** (`GeoTaggerMapMenuUiTest`, JavaScript über `executeScript` wie in `GeoTaggerMapUiTest`):
  - `zoomToAllAndToSelected`: München und Las Vegas; nach „Zoom to selected“ (München) enthält die Karte München, nicht Las Vegas; nach „Zoom to all“ beide.
  - `showImageInfoOpensThePopup`: `geoPopupOpen()` ist `true`, das Popup-HTML enthält den Dateinamen und „Meran“.
  - `popupOpensForAClusteredFile`: zwei Dateien 5 m voneinander, Zoom 10 (geclustert) → Popup offen.
  - `popupLinkSelectsNearby`: Klick per `document.querySelector('[data-link="radius-50"]').click()` → Auswahl wie in Task 3.
  - `mapMenuSelectsNearbyTheClickedPosition`: `setContextPosition` auf a.jpg, dann `mapSelectNearby100` → a.jpg und die Datei in 30 m, nicht die in 5 km.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerMapMenuUiTest` grün.
- [ ] **Step 5: Commit** `"Map: context menu with zoom and select nearby, image info popup"`

---

### Task 5: Koordinatenanzeige prüfen, Spec, README, Suite

- [ ] **Step 1: UI-Test** `GeoTaggerMapUiTest.coordinatesAreShown`:
  - nach `myMap.setView([45.5, 9.2], 12)` enthält `geoCoordinatesText()` die Zeile `Center: 45.50000 | 9.20000`;
  - nach `myMap.fire('mousemove', {latlng: L.latLng(45.535, 9.233)})` die Zeile `Mouse: 45.53500 | 9.23300`.
  - Die Anzeige gibt es seit Task 1, der Test ist also sofort grün. Den Nachweis liefert ein Mutations-Check: die Aktualisierung in `GeoMap.js` auskommentieren, GeoHelper bauen → Test rot; zurücknehmen, bauen → grün.
- [ ] **Step 2: Spec:**
  - „Hauptfenster“: Kontextmenü der Liste, Kartenmenü, Popup, Koordinatenanzeige;
  - „Datenfluss 2. Bearbeiten“: Übernehmen aus der Zwischenablage als ein Undo-Schritt, welche Felder, keine Zeitzone.
- [ ] **Step 3: README:** GeoHelper (`MapPopup`, Koordinatenanzeige, `LatLon.distanceTo`) und GeoTagger (Menüs).
- [ ] **Step 4:** `.\gradlew.bat build uiTest` in GeoTagger → alles grün.
- [ ] **Step 5: Commit** `"Spec and README: menus, clipboard and map of plan 9"`
- [ ] **Step 6: Manuell prüfen (Nutzer):**
  1. Maus über die Karte bewegen: „Mouse“ folgt, „Center“ ändert sich beim Verschieben.
  2. Rechtsklick auf ein Bild → „Copy coordinates“ → in Google Maps einfügen: Die Stelle stimmt.
  3. Koordinaten aus Google Maps kopieren → Bilder auswählen → „Paste data to n files“ → Position stimmt, Ctrl+Z nimmt es zurück.
  4. „Copy image data“ von einem Bild mit Ort → auf andere Bilder übernehmen → Ort und Position wie das Original.
  5. „Show in Explorer“ und „Open with default application“.
  6. Kartenmenü: „Zoom to all files“, „Zoom to selected files“, „Show image info“ → Popup; im Popup „< 50 m“ → Auswahl.
