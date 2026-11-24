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
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tf.geo.service.SrtmFormat;
import static org.junit.jupiter.api.Assertions.assertEquals;

class EsaMissingTilesTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 21);

    @BeforeEach
    void freshPreferences() {
        // started without the Gradle test tasks clear() would wipe the real settings
        Assumptions.assumeTrue("tf/geotagger/test".equals(System.getProperty("geotagger.preferences")),
                "needs -Dgeotagger.preferences=tf/geotagger/test - run it via Gradle");
        GeoTaggerPreferences.store().clear();
    }

    @Test
    void storedTilesComeBack() {
        EsaMissingTiles.add(List.of("N43E008"), TODAY);
        EsaMissingTiles.add(List.of("N44E008", "N43E008"), TODAY);

        assertEquals(Set.of("N43E008", "N44E008"), EsaMissingTiles.load(TODAY));
        assertEquals("N43E008=2026-11-21;N44E008=2026-11-21", GeoTaggerPreferences.SRTM1_NOT_AT_ESA.getAsString());
    }

    @Test
    void entriesExpireAfter30Days() {
        // ESA might add a tile - it is tried again after a month
        EsaMissingTiles.add(List.of("N43E008"), TODAY);

        assertEquals(Set.of("N43E008"), EsaMissingTiles.load(LocalDate.of(2026, 12, 20)));
        assertEquals(Set.of(), EsaMissingTiles.load(LocalDate.of(2026, 12, 22)));
    }

    @Test
    void unknownTextIsIgnored() {
        GeoTaggerPreferences.SRTM1_NOT_AT_ESA.put("x;N43E008=yesterday;readme=2026-11-21;;N44E008=2026-11-21");

        assertEquals(Set.of("N44E008"), EsaMissingTiles.load(TODAY));
    }

    @Test
    void srtm3TilesAreRememberedSeparately() {
        // plan 11: not even in the SRTM3 block of viewfinderpanoramas (open sea)
        EsaMissingTiles.add(SrtmFormat.SRTM3, List.of("N43E009"), TODAY);
        EsaMissingTiles.add(List.of("N43E008"), TODAY);

        assertEquals(Set.of("N43E009"), EsaMissingTiles.load(SrtmFormat.SRTM3, TODAY));
        assertEquals(Set.of("N43E008"), EsaMissingTiles.load(SrtmFormat.SRTM1, TODAY));
        assertEquals(Set.of("N43E008"), EsaMissingTiles.load(TODAY));
        assertEquals(Set.of(), EsaMissingTiles.load(SrtmFormat.SRTM3, LocalDate.of(2026, 12, 22)));
    }
}
