# GeoTagger Plan 12: Letzte GPX-Dateien, Punkt-Marker, Unterordner ohne Neuladen, Marker-Menü – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Die neuen Ideen des Nutzers vom 24.11.2026:
- „+ GPX“ mit einem Dropdown der zuletzt hinzugefügten GPX-Dateien, wie bei „Open folder“;
- ein Marker auf der Karte für den ausgewählten Punkt der Punktliste (rechts unten); ohne Auswahl verschwindet er;
- „Include subfolders“ einschalten: nur neue Dateien lesen, ohne neue Dateien gar nichts lesen;
- „Include subfolders“ ausschalten: die Dateien der Unterordner aus der Liste nehmen, ohne neu zu lesen;
- „Copy coordinates“ und „Copy image data“ im Kontextmenü eines Markers.

**Voraussetzung:** [Plan 11](2026-11-24-plan-11-xmp-objektiv-minors.md) ist umgesetzt. Neu gelesene Dateien bekommen ihre `.xmp`-Werte und Objektivnamen wie beim Laden.

**Architecture:**
- **GeoHelper `tf.geo.map`:** ein Positions-Marker (`showPosition` / `hidePosition`) und `markerIdAt(x, y)`, also welcher Marker an einer Stelle der Karte liegt.
- **GeoTagger:**
  - `TrackListPane`: „+ GPX“ wird ein `SplitMenuButton`;
  - `GeoTaggerPreferences`: eine eigene Liste der letzten GPX-Dateien;
  - Controller: Unterordner hinzufügen und entfernen ohne Neuladen;
  - `MapPane`: Kopieren im Marker-Menü, Marker des Track-Punkts.

**Tech Stack:** wie bisher.

**Spec:** [2026-11-03-geotagger-design.md](../specs/2026-11-03-geotagger-design.md).

## Global Constraints

- Alle Global Constraints der Pläne 5–11 gelten weiter:
  - Lizenzkopf;
  - Javadoc vollständig;
  - keine Warnungen;
  - kein Netz in Tests;
  - UI-Tests gezielt, volle Suite vor und nach dem Review;
  - `master`, Pushes macht der Nutzer;
  - `fire()` statt Robot-Klick.
- **GeoHelper zuerst** (Task 1): `.\gradlew.bat build` installiert nach mavenLocal; danach GeoTagger mit `--refresh-dependencies`.
- JavaHelper bleibt unverändert. `RecentFiles` speichert unter festen Schlüsseln (`recentFileName_<n>`), deshalb bekommt die GPX-Liste einen eigenen Einstellungs-Knoten statt einer JavaHelper-Änderung.

## Zur Prüfung durch den Nutzer

Diese Punkte hat der Plan selbst entschieden:
1. **„+ GPX“:**
   - Ein Klick auf den Knopf öffnet wie bisher die Dateiauswahl, der Pfeil daneben die letzten 10 GPX-Dateien.
   - Gemerkt werden Dateien, die über „+ GPX“ dazukommen; die GPX-Dateien des geöffneten Ordners nicht, die sind ohnehin da.
   - Nicht mehr vorhandene Dateien fallen aus der Liste.
2. **Punkt-Marker:** ein kleiner Kreis in einer eigenen Farbe (magenta), kein Datei-Marker, nicht ziehbar. Er verschwindet, wenn kein Punkt ausgewählt ist, auch wenn die Punktliste leer wird.
3. **Unterordner einschalten:**
   - Gelesen werden nur Dateien, die noch nicht in der Liste sind; ausstehende Änderungen und Undo bleiben.
   - Ohne neue Dateien meldet die Statuszeile `No further files in the subfolders`.
   - GPX-Dateien der Unterordner kommen in die Track-Liste.
4. **Unterordner ausschalten:**
   - Die Dateien der Unterordner gehen aus der Liste, ebenso ihre GPX-Dateien. Tracks, die über „+ GPX“ kamen, bleiben.
   - Haben Dateien der Unterordner ungespeicherte Änderungen, kommt vorher die bekannte Frage (Save / Discard / Cancel); „Cancel“ setzt das Häkchen zurück.
   - Die Undo-Liste wird danach geleert, wie bisher beim Neuladen, denn ihre Schritte könnten entfernte Dateien betreffen.
5. **Marker-Menü:** Die zwei Punkte stehen oben im Kontextmenü der Karte, nur wenn der Rechtsklick auf einem Datei-Marker liegt, nicht auf einem Cluster. Sie wirken auf die Datei dieses Markers, auch wenn sie nicht ausgewählt ist, wie in der Dateiliste.

## Review Focus

1. **Unterordner ein- und wieder ausschalten mit ungespeicherten Änderungen oben:** Die Änderung an a.jpg im Hauptordner überlebt beide Wechsel. → `GeoTaggerSubfoldersUiTest.topFolderChangesSurviveBothWays` (Task 4)
2. **Eine Datei des Unterordners ist ausgewählt bzw. hat ein offenes Popup, dann ausschalten:** Auswahl und Popup gehen mit, nichts zeigt auf die entfernte Datei. → `GeoTaggerSubfoldersUiTest.removedFilesLeaveSelectionAndPopup` (Task 4)
3. **Filter aktiv beim Einschalten:** Neue Dateien erscheinen nur, wenn sie den Filter erfüllen; die Zahl „x of y files“ stimmt. → `GeoTaggerSubfoldersUiTest.newFilesRespectTheFilter` (Task 4)
4. **Rechtsklick auf einen Cluster:** keine Kopierpunkte. → `GeoTaggerMapMenuUiTest.clusterHasNoCopyItems` (Task 5)
5. **Eine zuletzt benutzte GPX-Datei ist inzwischen gelöscht:** Sie steht nicht im Dropdown, und das Hinzufügen einer anderen stürzt nicht ab. → `GeoTaggerTrackUiTest.deletedRecentGpxIsDropped` (Task 3)

---

### Task 1: GeoHelper – Positions-Marker, Marker an einer Stelle

**Files (GeoHelper):** `tf/geo/map/LeafletMapView.java`, `resources/tf/geo/map/leaflet/GeoMap.js`, README

**Interfaces (Produces):**
- **`public void showPosition(LatLon position)`:** `L.circleMarker`, Radius 7, Farbe `#d000d0`, nicht interaktiv; ersetzt einen vorigen.
- **`public void hidePosition()`.**
- **`public Optional<String> markerIdAt(double x, double y)`:**
  - x/y relativ zur WebView wie `latLonAt`;
  - liefert die ID des Datei-Markers, dessen Symbol dort liegt (`document.elementFromPoint`, `.leaflet-marker-icon`);
  - für einen Cluster oder leere Karte leer, ebenso solange die Karte nicht bereit ist.
- **Für Tests in `GeoMap.js`:**
  - `geoPositionShown()` liefert `"lat,lng"` oder `null`;
  - `geoMarkerIconCenter(id)` liefert `[x, y]` der Symbolmitte oder `null`.

- [ ] **Step 1–4:** umsetzen → `.\gradlew.bat build` grün. Geprüft wird über die GeoTagger-UI-Tests in Task 2 und 5, wie in Plan 9; für jeden neuen JS-Teil zeigt dort ein Mutations-Check, dass der Test ihn prüft.
- [ ] **Step 5: Commit** `"Map: position marker and the marker at a point"`

---

### Task 2: Marker für den ausgewählten Track-Punkt

**Files:** `main/TrackPointsPane.java`, `main/MapPane.java`, `main/GeoTagger.java`; Test `GeoTaggerTrackUiTest`

**Interfaces:**
- `TrackPointsPane.setOnPointSelected(Consumer<LatLon>)` meldet auch `null`, wenn kein Punkt mehr ausgewählt ist.
- `MapPane.showPosition(LatLon)` / `hidePosition()`.
- Der Controller zentriert wie bisher und zeigt den Marker; bei `null` verschwindet der Marker.

- [ ] **Step 1: Fehlschlagender UI-Test** `GeoTaggerTrackUiTest.selectedPointGetsAMarker`:
  - Track laden, Punkt 3 auswählen → `geoPositionShown()` ist seine Position (± 1e-6);
  - Auswahl der Punktliste leeren → `null`;
  - Punkt wieder auswählen, dann den Track abwählen → `null`.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerTrackUiTest` grün.
- [ ] **Step 5: Commit** `"Track points: marker for the selected point"`

---

### Task 3: „+ GPX“ mit den letzten Dateien

**Files:** `main/TrackListPane.java`, `main/GeoTaggerPreferences.java`, `src/test/.../UiTestSupport.java`; Test `GeoTaggerTrackUiTest`

**Interfaces:**
- `static RecentFiles GeoTaggerPreferences.getRecentGpxFiles()`: `new RecentFiles(new NodePreferencesStore(<Knoten von GeoTagger>.node("recentGpxFiles")), 10)`.
- `UiTestSupport.preparePreferences` leert auch diesen Knoten.
- **`TrackListPane`:**
  - `addGpxButton` wird ein `SplitMenuButton` (Text „+ GPX“, ID bleibt);
  - die Menüpunkte haben die ID `recentGpx<n>` und den Pfad als Text, ohne Mnemonics;
  - ohne Einträge gibt es einen deaktivierten Punkt „No recent GPX files“;
  - package-private `void addGpxFiles(List<Path> files)` fügt hinzu (wie bisher `addTracks`), merkt die Dateien und baut das Dropdown neu; Dateiauswahl und Dropdown nutzen beide diese Methode.

- [ ] **Step 1: Fehlschlagende UI-Tests:**
  - `recentGpxFilesInTheDropdown`: `addGpxFiles([a.gpx])` → das Dropdown hat einen Punkt mit dem Pfad; einen anderen Ordner laden, Punkt auslösen → a.gpx ist wieder in der Track-Liste und auf der Karte.
  - `deletedRecentGpxIsDropped`: a.gpx merken, Datei löschen, `TrackListPane` neu aufbauen (bzw. Liste neu laden) → kein Punkt für a.gpx; `addGpxFiles([b.gpx])` funktioniert.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerTrackUiTest` grün.
- [ ] **Step 5: Commit** `"+ GPX: drop down with the recent GPX files"`

---

### Task 4: Unterordner ohne Neuladen

**Files:** `main/GeoTagger.java` (`includeSubfoldersChanged`), `main/TrackListPane.java`; Test `GeoTaggerSubfoldersUiTest` (neu)

**Interfaces:**
- **Einschalten:**
  - Als Hintergrundlauf (`runTask`, `busy`, Fortschritt `Reading new files: n / m`) wird `FolderScanner.scan(folder, true)` ausgeführt.
  - Neu sind Medien, die nicht in `files` sind; sie werden mit `MetadataReader.readChunked` gelesen und angehängt (Liste, Karte, Filter, Status), danach die `.xmp`-Übernahme und der Objektiv-Lauf für sie (Plan 11).
  - Neue GPX-Dateien kommen über `TrackListPane.addFolderTracks(List<Path>)` dazu; sie gelten nicht als „+ GPX“.
  - Ohne Neues: Statuszeile `No further files in the subfolders`, nichts wird gelesen.
- **Ausschalten:**
  - Entfernt werden die Dateien, deren Ordner nicht der geöffnete ist.
  - Hat eine davon Änderungen, kommt `confirmUnsavedChanges(proceed, notProceeded)` (bei „Cancel“ geht das Häkchen zurück).
  - Danach: aus `files` entfernen, Karte, Auswahl und Popup bereinigen, `TrackListPane.removeFolderTracks(List<Path>)` (nur Ordner-Tracks, geladene verlassen die Karte), Undo-Liste leeren, Status aktualisieren.
- `INCLUDE_SUBFOLDERS` wird wie bisher gemerkt.

- [ ] **Step 1: Fehlschlagende UI-Tests** (Ordner mit a.jpg oben, `sub/b.jpg`, `sub/t.gpx`):
  - `includingReadsOnlyNewFiles`: ohne Unterordner laden, a.jpg ändern, Häkchen setzen → a.jpg und b.jpg in der Liste, a.jpg ist dasselbe Objekt und hat die Änderung noch, t.gpx in der Track-Liste;
  - `includingWithoutNewFilesReadsNothing`: Ordner ohne Unterordner → Häkchen → Statuszeile wie oben, die Dateien sind dieselben Objekte;
  - `excludingRemovesWithoutReading`: mit Unterordnern laden, a.jpg ändern, Häkchen weg → nur a.jpg, mit der Änderung; t.gpx nicht mehr in der Liste;
  - `excludingAsksForChangesInSubfolders`: b.jpg ändern, Häkchen weg → Frage; „Cancel“ → Häkchen wieder gesetzt, b.jpg bleibt;
  - `topFolderChangesSurviveBothWays`, `removedFilesLeaveSelectionAndPopup`, `newFilesRespectTheFilter` (Review Focus).
  - Dialoge werden wie in Plan 8 über `asyncFx` beantwortet.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerSubfoldersUiTest` grün; die bisherigen Tests zu „Include subfolders“ (`GeoTaggerUiTest`) bleiben grün oder werden an das neue Verhalten angepasst (Ruling).
- [ ] **Step 5: Commit** `"Include subfolders: read only new files, remove without reading"`

---

### Task 5: Kopieren im Marker-Menü

**Files:** `main/MapPane.java`, `main/GeoTagger.java`; Test `GeoTaggerMapMenuUiTest`

**Interfaces:**
- `ContextMenu MapPane.mapMenuFor(LatLon position, MediaFile markerFile)`; die bisherige Variante ruft sie mit `null` auf.
- Neue Punkte ganz oben, mit Trenner:
  - `mapCopyCoordinatesItem` – „Copy coordinates“;
  - `mapCopyImageDataItem` – „Copy image data“.
  - Beide sind sichtbar nur mit `markerFile`.
- Der Rechtsklick ermittelt `markerFile` über `mapView.markerIdAt(x, y)` und `filesById`.
- `MapPane.setOnCopyCoordinates(Consumer<MediaFile>)`, `setOnCopyImageData(Consumer<MediaFile>)`; der Controller verdrahtet sie mit denselben Aktionen wie in der Dateiliste.

- [ ] **Step 1: Fehlschlagende UI-Tests** (Zwischenablage sichern und wiederherstellen wie in `GeoTaggerContextMenuUiTest`):
  - `markerMenuCopiesCoordinates`: `mapMenuFor(pos, a.jpg)` → `mapCopyCoordinatesItem` auslösen → Zwischenablage `46.500000, 11.500000`; b.jpg ist dabei ausgewählt.
  - `markerMenuCopiesImageData` → Text beginnt mit `GeoTagger`, enthält `City: Meran`.
  - `emptyMapHasNoCopyItems`: `mapMenuFor(pos, null)` → beide unsichtbar.
  - `markerIdAtFindsTheMarker`: `geoMarkerIconCenter(id)` → `mapView.markerIdAt(x, y)` ist die ID von a.jpg; an einer leeren Stelle leer.
  - `clusterHasNoCopyItems`: zwei Dateien 5 m auseinander, Zoom 10, Mitte des Cluster-Symbols → `markerIdAt` leer.
- [ ] **Step 2–4:** rot → umsetzen → `.\gradlew.bat build`, danach `.\gradlew.bat uiTest --tests tf.geotagger.main.GeoTaggerMapMenuUiTest` grün.
- [ ] **Step 5: Commit** `"Map: copy coordinates and image data from the marker menu"`

---

### Task 6: Spec, README, Suite

- [ ] **Step 1: Spec:** Track-Liste („+ GPX“ mit Dropdown), Punktliste (Marker), Hauptfenster („Include subfolders“ ohne Neuladen, Kopieren im Marker-Menü).
- [ ] **Step 2: README** beider Repos.
- [ ] **Step 3:** `.\gradlew.bat build uiTest` in GeoTagger → alles grün.
- [ ] **Step 4: Commit** `"Spec and README of plan 12"`
- [ ] **Step 5: Manuell prüfen (Nutzer):**
  1. Eine GPX über „+ GPX“ hinzufügen, GeoTagger neu starten: Sie steht im Dropdown und lässt sich von dort hinzufügen.
  2. Track auswählen, Punkte durchklicken: Der magenta Kreis wandert mit; ohne Auswahl ist er weg.
  3. Ordner mit ~1000 Bildern, „Include subfolders“ an und aus: ohne neue Dateien sofort fertig; aus geht ohne Neuladen.
  4. Rechtsklick auf einen Marker: „Copy coordinates“ und „Copy image data“; auf leerer Karte und auf einem Cluster nicht.
