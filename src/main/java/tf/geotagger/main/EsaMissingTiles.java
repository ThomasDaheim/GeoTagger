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

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import tf.geo.service.SrtmFormat;

/**
 * The SRTM tiles ESA has no SRTM1 file of (HTTP 404), in the preferences - they aren't offered for an upgrade, and a
 * missing one comes as SRTM3 (plan 8). Also the tiles not even their SRTM3 block has, e.g. on the open sea - they
 * aren't downloaded again (plan 11). Each entry is forgotten after 30 days: the server might add the tile.
 */
final class EsaMissingTiles {
    private static final int KEEP_DAYS = 30;
    private static final Pattern TILE_NAME = Pattern.compile("[NS]\\d{2}[EW]\\d{3}");

    private EsaMissingTiles() {
    }

    /**
     * @param today the current day
     * @return the tiles remembered within the last 30 days - unreadable entries are ignored
     */
    static Set<String> load(LocalDate today) {
        return load(SrtmFormat.SRTM1, today);
    }

    /**
     * @param format SRTM1: tiles ESA has no file of; SRTM3: tiles not even the SRTM3 block has (open sea, plan 11)
     * @param today the current day
     * @return the tiles remembered within the last 30 days - unreadable entries are ignored
     */
    static Set<String> load(SrtmFormat format, LocalDate today) {
        return entries(preference(format), today).keySet();
    }

    /**
     * @param tiles tiles ESA answered with 404 for
     * @param today the current day - the day of the answer
     */
    static void add(Collection<String> tiles, LocalDate today) {
        add(SrtmFormat.SRTM1, tiles, today);
    }

    /**
     * @param format SRTM1: tiles ESA answered with 404 for; SRTM3: tiles not in their SRTM3 block (plan 11)
     * @param tiles the tiles
     * @param today the current day - the day of the answer
     */
    static void add(SrtmFormat format, Collection<String> tiles, LocalDate today) {
        final GeoTaggerPreferences preference = preference(format);
        final Map<String, LocalDate> entries = new TreeMap<>(entries(preference, today));
        tiles.forEach(tile -> entries.put(tile, today));
        preference.put(entries.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining(";")));
    }

    private static GeoTaggerPreferences preference(SrtmFormat format) {
        return format == SrtmFormat.SRTM1 ? GeoTaggerPreferences.SRTM1_NOT_AT_ESA : GeoTaggerPreferences.SRTM3_MISSING;
    }

    // the stored entries that aren't expired - e.g. "N43E008=2026-11-21;N44E008=2026-11-21"
    private static Map<String, LocalDate> entries(GeoTaggerPreferences preference, LocalDate today) {
        final Map<String, LocalDate> entries = new TreeMap<>();
        for (String entry : preference.getAsString().split(";")) {
            final int equals = entry.indexOf('=');
            if (equals < 0) {
                continue;
            }
            final String tile = entry.substring(0, equals).trim();
            try {
                final LocalDate day = LocalDate.parse(entry.substring(equals + 1).trim());
                if (TILE_NAME.matcher(tile).matches() && !today.isAfter(day.plusDays(KEEP_DAYS))) {
                    entries.put(tile, day);
                }
            } catch (DateTimeParseException ex) {
                // not a day - ignored like any other unreadable entry
            }
        }
        return entries;
    }
}
