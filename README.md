# GeoTagger
JavaFX application to geotag photos and videos - version 1.0

Help: the [GeoTagger wiki](https://github.com/ThomasDaheim/GeoTagger/wiki) - also "Help" -> "Online help" (F1) in GeoTagger.

And why would anyone need a new geotagger?

My working horse for this job, GeoSetter 4.0.49, isn't maintained anymore. GeoTagger rebuilds the parts of it I still need, in Java / JavaFX:

* sync photos and videos from smartphone and DSLR with GPX tracks (incl. camera clock offset and time zone)
* set positions manually on a map
* add place (country, region, city, sublocation), altitude and time zone

All metadata is read and written with [ExifTool](https://exiftool.org) - one long running process via [ExifToolHelper](https://github.com/ThomasDaheim/ExifToolHelper).

## Installation

There is no installer yet - GeoTagger is built from the sources (details in the wiki, page [Installation](https://github.com/ThomasDaheim/GeoTagger/wiki/Installation)):

1. JDK 25 and [ExifTool](https://exiftool.org) (the Windows executable)
2. `gradlew build` in [JavaHelper](https://github.com/ThomasDaheim/JavaHelper), [ExifToolHelper](https://github.com/ThomasDaheim/ExifToolHelper) and [GeoHelper](https://github.com/ThomasDaheim/GeoHelper), then in GeoTagger
3. start `build\install\GeoTagger\bin\GeoTagger.bat` - at the first start GeoTagger looks for ExifTool on the PATH, otherwise it asks for it in the preferences. `GeoTagger.ico` next to it is the icon for a shortcut (shortcut -> Properties -> Change Icon...)

Optional: a free [GeoNames](https://www.geonames.org) user or a [Mapbox](https://www.mapbox.com) token for "Find place", an [openrouteservice](https://openrouteservice.org) key for "Find altitude".

## Features

Version 1.0:

* open a folder (optionally with subfolders), recently used folders - the list fills while the metadata is read; switching "Include subfolders" reads only the new files or just removes those of the subfolders
* file list with the values as columns - coordinates like GeoSetter (`N46°40'48.05"; E11°5'28.61"`), changed values in orange, columns can be hidden
* optional columns, hidden at first: make, model, lens, aperture, exposure time, ISO, focal length (also for 35 mm), file size, file date, image size, rating - sorted by value; lens names from the maker notes are read in the background where EXIF has none
* the `.xmp` of other programs (Lightroom `<name>.xmp`, darktable `<name.ext>.xmp`) is read too: coordinates, altitude and place the file doesn't have are offered as unsaved changes (one undo step), rating and camera data fill gaps
* combinable filters like GeoSetter's filter menu: coordinates, place, altitude (with / without), status (changed / unchanged), file type (images / RAW / videos) - a click switches a group to its next value, the number of listed files is shown once ("4 of 1150 files"), "Reset" shows all, the filter is restored at the next start (except the status)
* preview with navigation and "100 %" mode - RAW files and videos show their embedded preview
* edit dialog (Ctrl+E, double click, "Edit..."): coordinates, altitude, place fields and time zone - also for several files at once, one undo step per dialog
  * coordinates as decimal degrees (`46.5`, `46,5`) or degrees with hemisphere (`48° 08′ 14″ N`, `11° 34′ 32″ O`)
* undo / redo (Ctrl+Z / Ctrl+Y), save (Ctrl+S), open folder (Ctrl+O)
* map and image info as tabs - image info shows all tags of the selected file as ExifTool reports them
* context menu of the file list: copy coordinates (e.g. for Google Maps), copy image data (GeoTagger's values and all ExifTool tags), paste data to the selected files (coordinates and place, also plain coordinates like `45.535, 9.233`; one undo step), invert selection, select nearby (same position, < 10 m ... < 1000 m), show in Explorer, open with the default application
* map (Leaflet via [GeoHelper](https://github.com/ThomasDaheim/GeoHelper)) with clustered markers - saved positions blue, changed ones orange, selected files red
  * coordinates of the mouse and of the map center like GPXEditor
  * context menu: paste data to the selected files (like in the file list), zoom to all / to the selected files, image info as popup (place, camera, exposure, with "Copy image data" and "Select nearby"), select nearby the clicked position
  * set positions by dragging files from the list onto the map, by "Set position of n files here" (right click) or by dragging a selected marker
  * right click on a marker: copy its coordinates or image data; clicking a marker selects its file, Ctrl + drag selects all files in the rectangle (with Shift: added to the selection)
* track list: GPX files of the folder, check to load and show them on the map, "+ GPX" for files from elsewhere, its drop down lists the recently added ones
  * colours from the GPX file (gpx_style or Garmin DisplayColor), each segment as its own line
  * the points of the selected tracks with time, coordinates, distance and elevation - selecting one centres the map and marks it with a circle
* "Find place": country code, country, state, city and sublocation from the coordinates with [GeoNames](https://www.geonames.org) (free user account) or [Mapbox](https://www.mapbox.com) (access token) - set in the preferences, together with the language of the names
  * for the selected files (their place is overwritten), or without selection for all listed files without place
  * several districts or places nearby (GeoNames): a window to choose like GeoSetter's, with distances and editable fields - "Use for all" gives the values to all files of the run not decided yet, "Nearest for all" for no more questions in this run, "Cancel all" stops the run without changing any file
  * one request per ~100 m cell, cached for the session; one undo step per run
  * "Check" in the preferences tries the service with the values typed in
* "Find altitude": altitude from the coordinates - from local SRTM files (.hgt), the gaps from [openrouteservice](https://openrouteservice.org) (API key), or only one of the two - set in the preferences
  * for the selected files (their altitude is overwritten), or without selection for all listed files without altitude
  * missing SRTM tiles are downloaded after a question - SRTM1 from ESA (default, 30 m; outside 60° N - 56° S SRTM3) or SRTM3 from viewfinderpanoramas.org
  * with SRTM1 set, SRTM3 tiles already in the folder are offered for an upgrade - SRTM3 (90 m) is too coarse on steep slopes
  * tiles ESA doesn't have (e.g. on the coast) are remembered for 30 days: no upgrade offered, a missing one comes as SRTM3
  * bilinear interpolation (default) or the nearest grid point; one undo step per run
* "Track sync...": positions from GPX tracks by the capture time - like GeoSetter's synchronisation
  * tracks: the loaded ones, a GPX file or all GPX files of a folder with its subfolders (read in the background, kept for the session)
  * files without coordinates, or the selection (optionally overwriting their coordinates)
  * camera time zone suggested from the maker notes of the camera files (Canon) or OffsetTimeOriginal - the dialog tells where it comes from; additional offset with a live camera clock to compare with the camera display
  * preview that updates with every change: matched (green), large gap (orange), no match (grey); interpolation or nearest point, maximum time difference, altitude and time zone from the track
  * one undo step, the map shows the files afterwards; the last parameters (all but the time zone) are remembered
* "Help": "Online help" (F1) opens the [wiki](https://github.com/ThomasDaheim/GeoTagger/wiki), "About GeoTagger" shows version, license and the ExifTool in use

Planned next: replacing GeoSetter in the image workflow (see the spec, "Ablösung von GeoSetter"). The time zone isn't derived from the coordinates - it comes from the file, the track sync or the edit dialog.

## Notes

* Note on saving: changes are collected and written only on "Save". ExifTool keeps the original as `*_original`; the saved file gets the file timestamps of the original. Files changed outside GeoTagger since loading are skipped and keep their changes.
* Note on formats: JPEG, TIFF, PNG, HEIC, RAW (CR2, CR3, NEF, ARW, DNG, ...) and videos (MOV, MP4, M4V) are written directly. For AVI and MTS an XMP sidecar `<name>.xmp` is written instead.
* Note on ExifTool: GeoTagger looks for ExifTool on the PATH at the first start; otherwise select the executable under "Preferences...".
* Note on building: GeoTagger needs [JavaHelper](https://github.com/ThomasDaheim/JavaHelper), [ExifToolHelper](https://github.com/ThomasDaheim/ExifToolHelper) and [GeoHelper](https://github.com/ThomasDaheim/GeoHelper) in the local maven repo - run "gradlew build" in those projects first. Requires JDK 25; Gradle comes via the wrapper.
* Note on running: "gradlew build" (or "gradlew installDist") creates start scripts - start `build\install\GeoTagger\bin\GeoTagger.bat`, about 3 s faster than "gradlew run". Both put JavaFX on the module path (see build.gradle).
* Note on tests:
  * "gradlew test" runs all tests without UI. Tests that need ExifTool look for it in the environment variable EXIFTOOL_PATH and then on the PATH - without it they are skipped.
  * "gradlew uiTest" runs the UI tests (TestFX). They open windows and move the mouse - keep your hands off mouse and keyboard meanwhile.
  * Suites for the IDE: tf.geotagger.testsuites.NonUITests and UITests.
  * Tests use their own preferences node, the real settings stay untouched.
  * Real camera files for the round trip test go into src/test/resources/samples - they are git-ignored.
* Note on the wiki: "gradlew wikiScreenshots" creates its screenshots under build/wiki-screenshots/images - from a generated sample folder in Barcelona, on the screen (hands off), with the internet for the map tiles. It is no test and never runs with the tests. The icon is docs/icon/GeoTagger.svg; docs/icon/make-icons.ps1 renders the PNGs and the ICO from it.
* Note on design: specification and implementation plans are in docs/superpowers.
