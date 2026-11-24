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
package tf.geotagger.edit;

import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tf.geo.LatLon;
import tf.geotagger.model.Field;
import tf.geotagger.model.MediaFile;
import tf.geotagger.model.MediaType;
import tf.geotagger.model.Snapshot;
import static org.junit.jupiter.api.Assertions.assertEquals;

class NearbyFilesTest {
    private static final LatLon CENTER = new LatLon(45.5, 9.2);
    // about 1 m of latitude in degrees
    private static final double METER = 1 / 111_195.0;

    private static MediaFile file(String name, Double latitude, Double longitude) {
        final Map<Field, Object> values = latitude == null ? Map.of() : Map.of(Field.LATITUDE, latitude, Field.LONGITUDE, longitude);
        return new MediaFile(Path.of("C:/fotos/" + name), MediaType.IMAGE, new Snapshot(null, FileTime.fromMillis(0), values));
    }

    @Test
    void withinTheRadiusInTheirOrder() {
        final MediaFile far = file("far.jpg", 45.5 + 2000 * METER, 9.2);
        final MediaFile near = file("near.jpg", 45.5 + 5 * METER, 9.2);
        final MediaFile middle = file("middle.jpg", 45.5 - 40 * METER, 9.2);

        assertEquals(List.of(near, middle), NearbyFiles.within(List.of(far, near, middle), CENTER, 50));
        assertEquals(List.of(near), NearbyFiles.within(List.of(far, near, middle), CENTER, 10));
    }

    @Test
    void filesWithoutCoordinatesAreSkipped() {
        final MediaFile same = file("same.jpg", 45.5, 9.2);

        assertEquals(List.of(same), NearbyFiles.within(List.of(file("none.jpg", null, null), same), CENTER, 1));
    }

    @Test
    void labels() {
        assertEquals(List.of(1.0, 10.0, 50.0, 100.0, 500.0, 1000.0), NearbyFiles.RADII);
        assertEquals("Same position", NearbyFiles.label(1));
        // plan 11: 10 m itself is within - "≤", not "<"
        assertEquals("≤ 10 m", NearbyFiles.label(10));
        assertEquals("≤ 1000 m", NearbyFiles.label(1000));
    }
}
