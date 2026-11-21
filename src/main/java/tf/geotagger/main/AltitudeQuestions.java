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

import java.util.List;
import java.util.stream.Stream;

/**
 * Texts of "Find altitude" for the user.
 */
final class AltitudeQuestions {
    // tile names in the question at most
    private static final int SHOWN_TILES = 5;
    // largest downloads seen (17.11.2026): block L32 of viewfinderpanoramas 36 MB, tile N46E011 of ESA 15 MB
    private static final int SRTM3_BLOCK_MB = 36;
    private static final int SRTM1_TILE_MB = 15;

    /**
     * The tiles to ask for before "Find altitude".
     *
     * @param missing tiles not in the SRTM folder
     * @param upgrades tiles there as SRTM3 only, although SRTM1 is wanted (plan 7)
     */
    record Tiles(List<String> missing, List<String> upgrades) {
        /**
         * @return missing and upgrades, sorted
         */
        List<String> all() {
            return Stream.concat(missing.stream(), upgrades.stream()).sorted().toList();
        }

        /**
         * @return true if there is nothing to download
         */
        boolean isEmpty() {
            return missing.isEmpty() && upgrades.isEmpty();
        }
    }

    private AltitudeQuestions() {
    }

    /**
     * @param missing tiles not in the SRTM folder
     * @param upgrades tiles there as SRTM3 only, although SRTM1 is wanted
     * @param srtm1Downloads SRTM1 tiles to download (one zip each)
     * @param srtm3Downloads SRTM3 blocks to download (several tiles each)
     * @return e.g. "1 SRTM tile missing (N46E011), 2 only as SRTM3 (N45E009, N45E010) - download now (up to 45 MB)?"
     */
    static String download(List<String> missing, List<String> upgrades, int srtm1Downloads, int srtm3Downloads) {
        final int megabytes = srtm1Downloads * SRTM1_TILE_MB + srtm3Downloads * SRTM3_BLOCK_MB;
        final String size = " (up to " + megabytes + " MB)?";
        if (missing.isEmpty()) {
            return tiles(upgrades) + " only as SRTM3 (" + names(upgrades) + ") - download SRTM1, better in the mountains" + size;
        }
        final String text = tiles(missing) + " missing (" + names(missing) + ")";
        if (upgrades.isEmpty()) {
            return text + " - download now" + size;
        }
        return text + ", " + upgrades.size() + " only as SRTM3 (" + names(upgrades) + ") - download now" + size;
    }

    private static String tiles(List<String> tiles) {
        return tiles.size() + (tiles.size() == 1 ? " SRTM tile" : " SRTM tiles");
    }

    private static String names(List<String> tiles) {
        return String.join(", ", tiles.subList(0, Math.min(SHOWN_TILES, tiles.size()))) + (tiles.size() > SHOWN_TILES ? ", ..." : "");
    }
}
