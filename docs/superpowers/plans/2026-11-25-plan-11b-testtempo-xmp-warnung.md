# GeoTagger Plan 11b: Schnellere, stabilere Tests und Warnung bei XMP-Widerspruch – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax.

**Goal:** Vor Plan 12 (Nutzerentscheidung vom 25.11.2026, „so können wir nicht weitermachen“):
- die Testzeit je Plan senken und die Wackler der UI-Tests beseitigen. Plan 11 brauchte 46 von 72 Minuten für Gradle-Läufe, davon 24 Minuten für drei volle UI-Suiten und rund 8 Minuten für Wiederholungen wegen verlorener Robot-Klicks.
- I4 aus dem Review von Plan 11: Wenn Datei und `.xmp` sich widersprechen, gibt es eine Warnung. Ob GeoTagger dann die `.xmp` schreibt oder löscht, klärt ein späterer Durchgang.

**Spec:** [2026-11-03-geotagger-design.md](../specs/2026-11-03-geotagger-design.md). Vorgänger: [Plan 11](2026-11-24-plan-11-xmp-objektiv-minors.md).

## Global Constraints

Wie Plan 11; die Tests bleiben fachlich gleich. Ein Test wird nur umgebaut, nicht abgeschwächt: Was er prüfte, prüft er weiter.

## Zur Prüfung durch den Nutzer

1. **Echte Maus- und Tastatureingaben bleiben dort, wo die Eingabe selbst geprüft wird.** Das sind z. B. Ctrl+E, Ctrl+S, Ctrl+Z, Doppelklick, Ziehen von Spaltenkopf und Marker, Ctrl+Ziehen auf der Karte, Drag & Drop auf die Karte und das Tippen im Bearbeiten-Dialog in den Tests zu Tippen und Undo im Feld. Alle anderen Tests klicken nicht mehr, sondern lösen per `fire()` aus und setzen Text direkt.
2. **Wiederholung:** Ein fehlgeschlagener UI-Test wird im selben Lauf einmal wiederholt (Gradle-Plugin `org.gradle.test-retry`, nur `uiTest`). Besteht er dann, ist der Lauf grün; der Test steht im Bericht und im Ledger, damit echte sporadische Fehler auffallen.
3. **Warnung bei Widerspruch (I4):** Nach dem Laden gibt es einen Dialog, wenn
   - die `.xmp` Werte hat, die der Datei fehlen. Sie werden wie bisher als ungespeicherte Änderung angeboten; der Dialog sagt, dass „Save“ sie in die Datei schreibt und Ctrl+Z sie zurücknimmt. Das deckt auch den Fall ab, dass sie in GeoTagger gelöscht wurden.
   - oder die `.xmp` andere Werte hat als die Datei (Koordinaten mehr als 50 m auseinander, andere Höhe auf ±1 m, anderer Ort ohne Groß-/Kleinschreibung). Hier bleiben die Werte der Datei.
   - Der Dialog nennt die Zahl der Dateien je Fall und bis zu 10 Dateinamen. Er kommt einmal je Laden.
4. **Volle Suite parallel zum Abschluss-Review:** Das ist eine Arbeitsregel und kein Code; sie steht im Projektgedächtnis.

---

### Task 1: Gradle – Wiederholung, Configuration Cache, ein Aufruf für Unit- und gezielte UI-Tests

- `plugins { id 'org.gradle.test-retry' version '<aktuelle, Gradle-9-taugliche>' }`, für `uiTest`: `retry { maxRetries = 1; maxFailures = 5; failOnPassedAfterRetry = false }`.
- `gradle.properties`: `org.gradle.configuration-cache=true`. Was der Cache nicht verträgt, wird angepasst (z. B. `startScripts doLast`).
- `-PuiTests=<Klasse>[,<Klasse>.<methode>...]` filtert `uiTest` (`filter.includeTestsMatching`). Damit läuft `gradlew build uiTest -PuiTests=…` in **einem** Aufruf; `--tests` bleibt wie bisher nutzbar.
- Prüfen: `gradlew build uiTest -PuiTests=tf.geotagger.main.GeoTaggerXmpUiTest` grün, zweiter Aufruf mit „Reusing configuration cache“.
- Commit `"Build: retry flaky UI tests once, configuration cache, -PuiTests"`

### Task 2: Alte UI-Tests ohne Robot-Klick und Robot-Tippen

- `UiTestSupport`:
  - `edit(robot, values)` öffnet den Dialog per `fire()` auf „Edit…“, setzt die Felder per `setText` und löst OK per `fire()` aus;
  - `editByTyping(...)` behält das echte Tippen für die Tests, die es prüfen;
  - `openEditDialog` bleibt mit Ctrl+E für den Tastenkürzel-Test.
- Jede Testklasse mit `clickOn` / `write` / `push`: auf `fire()` bzw. direkte Aufrufe umstellen, außer den Fällen aus „Zur Prüfung“ 1.
- Prüfen: alle umgebauten Klassen gezielt grün; die Suite-Zeit vorher und nachher ins Ledger.
- Commit `"UI tests: fire() and setText instead of robot clicks and typing where the input itself isn't tested"`

### Task 3: Versuch ohne Bildschirm (Monocle), höchstens 30 Minuten

- TestFX-Monocle (`org.testfx:openjfx-monocle`, passende Version) als `testRuntimeOnly`, ein eigener Task `uiTestHeadless` mit `testfx.robot=glass`, `testfx.headless=true`, `prism.order=sw`, `glass.platform=Monocle`, `monocle.platform=Headless`.
- Probe mit `GeoTaggerMapMenuUiTest` (WebView/Leaflet) und `GeoTaggerEditUiTest`.
- Läuft beides: Bericht mit Zeiten, `uiTest` bleibt wie es ist, Umstellung entscheidet der Nutzer. Läuft es nicht: Befund ins Ledger, wieder entfernen.
- Commit nur bei Erfolg: `"uiTestHeadless: UI tests with Monocle"`
- **Ergebnis und Nutzerentscheidung (25.11.2026):** Der Versuch lief erfolgreich: alle UI-Tests grün, 282 s statt 507 s für die volle Suite, kein Wackler. Danach wurde `uiTest` zum Lauf ohne Bildschirm, der bisherige Lauf heißt `uiTestScreen` und läuft einmal pro Plan vor der manuellen Prüfung.

### Task 4: Warnung bei Widerspruch Datei / `.xmp` (I4)

- `Snapshot` bekommt `Set<Field> xmpConflicts`: Felder, in denen Datei und `.xmp` beide einen Wert haben und sich widersprechen (Regeln aus „Zur Prüfung“ 3). Für Sidecar-Formate leer.
- `MetadataReader` füllt es. Test `MetadataReaderTest.xmpConflictsAreReported`: Datei 48.1/11.6 Stadt „Bozen“, `.xmp` 46.5/11.5 Stadt „Meran“ → `LATITUDE`, `LONGITUDE`, `CITY`; gleiche Werte → leer.
- Controller: Nach dem Laden (nach `takeXmpValues`) zeigt `ShowAlerts` eine Warnung „Values of .xmp files“ mit beiden Fällen. Für UI-Tests ersetzbar (package-private `setXmpWarning(Consumer<String>)`).
- UI-Test `GeoTaggerXmpUiTest.contradictionIsWarned`: a.jpg mit Koordinaten, `a.xmp` mit anderen → Warnung mit `a.jpg`; ohne Widerspruch keine Warnung.
- Spec: Abschnitt „`.xmp` anderer Programme“.
- Commit `"Warning when the .xmp contradicts the file"`

### Task 5: Suite, Review, Bericht

- `gradlew build uiTest` einmal gestartet; parallel ein frischer Reviewer (opus) über Plan 11b.
- Korrekturen wie gewohnt; installDist; Bericht mit Zeiten (vorher / nachher).
