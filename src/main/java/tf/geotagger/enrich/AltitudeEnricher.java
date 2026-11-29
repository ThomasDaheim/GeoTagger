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
package tf.geotagger.enrich;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import tf.geo.LatLon;
import tf.geo.service.ElevationLookup;
import tf.geo.service.ElevationProvider;
import tf.geo.service.Sleeper;
import tf.geotagger.model.MediaFile;

/**
 * Looks up the altitudes of files - each position once (no grid: the altitude changes within meters), first from the
 * local SRTM tiles, the gaps from openrouteservice in blocks with a pause between them and retries with growing
 * waits. Runs in a background thread. The lookup itself is GeoHelper's ElevationLookup (shared with GPXEditor since
 * GeoHelper 1.1); here the files are mapped to their positions and the altitudes rounded to 0.1 m.
 */
public final class AltitudeEnricher {
    private final ElevationLookup lookup;

    /**
     * @param srtm local SRTM tiles - may be null if the source doesn't use them
     * @param ors openrouteservice - may be null if the source doesn't use it
     * @param source which of the two to ask
     * @param sleeper waits between requests
     * @param orsInterval pause between two requests to openrouteservice
     */
    public AltitudeEnricher(ElevationProvider srtm, ElevationProvider ors, AltitudeSource source, Sleeper sleeper,
            Duration orsInterval) {
        this.lookup = new ElevationLookup(srtm, ors, source.elevationSource(), sleeper, orsInterval);
    }

    /**
     * @param files files to look up - those without coordinates are skipped
     * @param progress called with (positions done, positions in total) after SRTM and after each openrouteservice block
     * @return altitudes found, files without altitude and failed files
     * @throws InterruptedException if the thread was interrupted while waiting
     */
    public AltitudeRun run(List<MediaFile> files, BiConsumer<Integer, Integer> progress) throws InterruptedException {
        final Map<LatLon, List<MediaFile>> positions = new LinkedHashMap<>();
        for (MediaFile file : files) {
            if (file.hasCoordinates()) {
                positions.computeIfAbsent(new LatLon(file.latitude(), file.longitude()), position -> new ArrayList<>()).add(file);
            }
        }
        if (positions.isEmpty()) {
            return new AltitudeRun(Map.of(), List.of(), List.of(), null);
        }
        final ElevationLookup.Result result = lookup.lookup(new ArrayList<>(positions.keySet()), progress);

        final Map<MediaFile, Double> altitudes = new LinkedHashMap<>();
        result.found().forEach((position, altitude) -> positions.get(position)
                .forEach(file -> altitudes.put(file, Math.round(altitude * 10) / 10.0)));
        final List<MediaFile> notFound = new ArrayList<>();
        result.notFound().forEach(position -> notFound.addAll(positions.get(position)));
        final List<MediaFile> failed = new ArrayList<>();
        result.failed().forEach(position -> failed.addAll(positions.get(position)));
        return new AltitudeRun(altitudes, notFound, failed, result.problem());
    }
}
