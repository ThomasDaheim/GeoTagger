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

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tf.geotagger.model.FileFilter;
import tf.geotagger.model.FileFilter.Change;
import tf.geotagger.model.FileFilter.Kind;
import tf.geotagger.model.FileFilter.Presence;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FilterSettingsTest {
    @BeforeEach
    void freshPreferences() {
        // started without the Gradle test tasks clear() would wipe the real settings
        Assumptions.assumeTrue("tf/geotagger/test".equals(System.getProperty("geotagger.preferences")),
                "needs -Dgeotagger.preferences=tf/geotagger/test - run it via Gradle");
        GeoTaggerPreferences.store().clear();
    }

    @Test
    void nothingStoredIsAll() {
        assertEquals(FileFilter.all(), FilterSettings.load());
    }

    @Test
    void storedFilterComesBack() {
        final FileFilter filter = new FileFilter(Presence.WITH, Presence.WITHOUT, Presence.WITH, Change.ANY, Kind.RAW);

        FilterSettings.store(filter);

        assertEquals(filter, FilterSettings.load());
    }

    @Test
    void statusIsNotRestored() {
        // final review of plan 7: nothing is changed right after loading - a restored "Changed" gave an empty list
        FilterSettings.store(new FileFilter(Presence.WITH, Presence.ANY, Presence.ANY, Change.CHANGED, Kind.ANY));

        assertEquals(new FileFilter(Presence.WITH, Presence.ANY, Presence.ANY, Change.ANY, Kind.ANY), FilterSettings.load());
    }

    @Test
    void unknownStoredValueIsAny() {
        // e.g. a value of the fixed filters before plan 7 - or anything else
        GeoTaggerPreferences.FILTER_COORDINATES.put("WITHOUT_COORDINATES");
        GeoTaggerPreferences.FILTER_KIND.put("x");

        assertEquals(FileFilter.all(), FilterSettings.load());
    }
}
