/*
 * Copyright (c) 2014ff Thomas Feuster
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * 1. Redistributions of source code must retain the above copyright
 *    notice, this list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright
 *    notice, this list of conditions and the following disclaimer in the
 *    documentation and/or other materials provided with the distribution.
 * 3. The name of the author may not be used to endorse or promote products
 *    derived from this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE AUTHOR ``AS IS'' AND ANY EXPRESS OR
 * IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES
 * OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 * IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR ANY DIRECT, INDIRECT,
 * INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT
 * NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF
 * THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package tf.geotagger.main;

import java.util.prefs.Preferences;
import tf.geo.service.SrtmFormat;
import tf.geo.service.SrtmInterpolation;
import tf.geotagger.enrich.AltitudeSource;
import tf.geotagger.enrich.PlaceService;
import tf.geotagger.model.FileFilter;
import tf.geotagger.sync.TrackSource;
import tf.helper.general.IPreferencesStore;
import tf.helper.general.ITypedPreference;
import tf.helper.general.NodePreferencesStore;
import tf.helper.general.RecentFiles;

/**
 * Preferences of GeoTagger, stored with java.util.prefs via JavaHelper's NodePreferencesStore - see plan 5a.
 */
public enum GeoTaggerPreferences implements ITypedPreference {
    RECENT_WINDOW_WIDTH("recentWindowWidth", Double.toString(1400), Double.class),
    RECENT_WINDOW_HEIGHT("recentWindowHeight", Double.toString(900), Double.class),
    RECENT_WINDOW_LEFT("recentWindowLeft", Double.toString(-1), Double.class),
    RECENT_WINDOW_TOP("recentWindowTop", Double.toString(-1), Double.class),
    // list vs. preview
    RECENT_LEFT_DIVIDER_POS("recentLeftDividerPos", Double.toString(0.55), Double.class),
    // left side vs. right side
    RECENT_CENTRAL_DIVIDER_POS("recentCentralDividerPos", Double.toString(0.5), Double.class),
    // tabs map / image info vs. GPX section - new key since plan 4c: the old one split map and details
    RECENT_RIGHT_DIVIDER_POS("recentTabsDividerPos", Double.toString(0.65), Double.class),
    // track list vs. track points
    RECENT_TRACK_DIVIDER_POS("recentTrackDividerPos", Double.toString(0.45), Double.class),

    EXIFTOOL_PATH("exifToolPath", "", String.class),
    // "Find place": the service, its credentials and the language of the names ("" = default of the service)
    PLACE_SERVICE("placeService", PlaceService.GEONAMES.name(), PlaceService.class),
    GEONAMES_USERNAME("geoNamesUsername", "", String.class),
    MAPBOX_ACCESS_TOKEN("mapboxAccessToken", "", String.class),
    PLACE_LANGUAGE("placeLanguage", "de", String.class),
    // more than one place (e.g. districts) within this distance in km: the user chooses - 0 never asks
    PLACE_CHOICE_RADIUS_KM("placeChoiceRadiusKm", "1.0", Double.class),
    // "Find altitude": the source, the local SRTM files and how they are read, the key of openrouteservice
    ALTITUDE_SOURCE("altitudeSource", AltitudeSource.SRTM_FIRST.name(), AltitudeSource.class),
    SRTM_FOLDER("srtmFolder", "", String.class),
    // SRTM1 (SRTM3 outside 60° N - 56° S) since plan 7 - SRTM3 is too coarse on steep slopes (user decision 19.11.2026)
    SRTM_DOWNLOAD_FORMAT("srtmDownloadFormat", SrtmFormat.SRTM1.name(), SrtmFormat.class),
    // tiles ESA has no SRTM1 file of (HTTP 404) with the day of the answer, e.g. "N43E008=2026-11-21;..." - see
    // EsaMissingTiles (plan 8)
    SRTM1_NOT_AT_ESA("srtm1NotAtEsa", "", String.class),
    // tiles not even their SRTM3 block has (open sea), same format - see EsaMissingTiles (plan 11)
    SRTM3_MISSING("srtm3Missing", "", String.class),
    SRTM_INTERPOLATION("srtmInterpolation", SrtmInterpolation.BILINEAR.name(), SrtmInterpolation.class),
    ORS_API_KEY("orsApiKey", "", String.class),
    // track sync dialog: the last used parameters - all but the camera zone, that comes from the files (user decision
    // 18.11.2026)
    SYNC_TRACK_SOURCE("syncTrackSource", TrackSource.LOADED_TRACKS.name(), TrackSource.class),
    SYNC_GPX_FILE("syncGpxFile", "", String.class),
    SYNC_GPX_FOLDER("syncGpxFolder", "", String.class),
    SYNC_OFFSET_SECONDS("syncOffsetSeconds", "0", Long.class),
    SYNC_MAX_GAP_MINUTES("syncMaxGapMinutes", "30", Long.class),
    SYNC_INTERPOLATE("syncInterpolate", Boolean.toString(true), Boolean.class),
    SYNC_ONLY_PAST("syncOnlyPast", Boolean.toString(false), Boolean.class),
    SYNC_TAKE_ALTITUDE("syncTakeAltitude", Boolean.toString(true), Boolean.class),
    SYNC_WRITE_TIME_ZONE("syncWriteTimeZone", Boolean.toString(false), Boolean.class),
    SYNC_OVERWRITE("syncOverwrite", Boolean.toString(false), Boolean.class),
    // filter of the file list, restored at the next start (plan 7)
    FILTER_COORDINATES("filterCoordinates", FileFilter.Presence.ANY.name(), FileFilter.Presence.class),
    FILTER_PLACE("filterPlace", FileFilter.Presence.ANY.name(), FileFilter.Presence.class),
    FILTER_ALTITUDE("filterAltitude", FileFilter.Presence.ANY.name(), FileFilter.Presence.class),
    FILTER_KIND("filterKind", FileFilter.Kind.ANY.name(), FileFilter.Kind.class),
    RECENT_FOLDER("recentFolder", System.getProperty("user.home"), String.class),
    INCLUDE_SUBFOLDERS("includeSubfolders", Boolean.toString(false), Boolean.class);

    // additional preferences not handled here as enums
    // tableview settings: ColumnOrder, ColumnWidth, ColumnVisibility, SortOrder - see tf.helper.javafx.TableViewPreferences

    private static final NodePreferencesStore STORE = new NodePreferencesStore(preferencesNode());

    // recently opened folders - like the recent files of GPXEditor
    private static final RecentFiles RECENT_FOLDERS = new RecentFiles(STORE, 10, true);
    // GPX files added recently with "+ GPX" (plan 12) - a node of its own: RecentFiles always uses the same keys
    static final String RECENT_GPX_NODE = "recentGpxFiles";
    private static final RecentFiles RECENT_GPX_FILES = new RecentFiles(new NodePreferencesStore(preferencesNode().node(RECENT_GPX_NODE)), 10);

    private final String key;
    private final String defaultValue;
    private final Class<?> valueClass;

    GeoTaggerPreferences(final String key, final String defaultValue, final Class<?> valueClass) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.valueClass = valueClass;
    }

    // tests use their own node (set by the Gradle test tasks) - the real settings stay untouched
    private static Preferences preferencesNode() {
        final String testNode = System.getProperty("geotagger.preferences");
        if (testNode != null && !testNode.isBlank()) {
            return Preferences.userRoot().node(testNode);
        }
        return Preferences.userNodeForPackage(GeoTaggerManager.class);
    }

    /**
     * @return the store of all preferences of GeoTagger - also for TableViewPreferences and the like
     */
    public static NodePreferencesStore store() {
        return STORE;
    }

    /**
     * @return the recently opened folders
     */
    public static RecentFiles getRecentFolders() {
        return RECENT_FOLDERS;
    }

    /**
     * @return the GPX files added recently with "+ GPX" (plan 12)
     */
    public static RecentFiles getRecentGpxFiles() {
        return RECENT_GPX_FILES;
    }

    @Override
    public String getKey() {
        return key;
    }

    @Override
    public String getDefaultValue() {
        return defaultValue;
    }

    @Override
    public Class<?> getValueClass() {
        return valueClass;
    }

    @Override
    public IPreferencesStore getStore() {
        return STORE;
    }
}
