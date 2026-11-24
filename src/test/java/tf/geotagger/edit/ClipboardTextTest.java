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
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tf.geotagger.model.Field;
import tf.geotagger.model.MediaFile;
import tf.geotagger.model.MediaType;
import tf.geotagger.model.Snapshot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClipboardTextTest {
    private static final double DELTA = 1e-6;

    private static MediaFile torno() {
        final Map<Field, Object> values = new EnumMap<>(Field.class);
        values.put(Field.LATITUDE, 45.856203);
        values.put(Field.LONGITUDE, 9.119572);
        values.put(Field.ALTITUDE, 46.5);
        values.put(Field.COUNTRY_CODE, "IT");
        values.put(Field.COUNTRY, "Italien");
        values.put(Field.STATE, "Lombardei");
        values.put(Field.CITY, "Como");
        return new MediaFile(Path.of("C:/fotos/IMG_5846.CR2"), MediaType.IMAGE, new Snapshot(null, FileTime.fromMillis(0), values));
    }

    @Test
    void coordinatesWithSixDecimals() {
        assertEquals("45.856203, 9.119572", ClipboardText.coordinates(45.8562031, 9.1195719));
        assertEquals("-33.000000, -70.500000", ClipboardText.coordinates(-33, -70.5));
    }

    @Test
    void imageDataStartsWithTheCurrentValues() {
        // plan 9: the block shows unsaved changes - the tags below are those of the saved file
        final MediaFile file = torno();
        file.set(Field.CITY, "Torno");
        final Map<String, String> tags = new LinkedHashMap<>();
        tags.put("GPS:GPSLatitude", "45 deg 51' 22.33\" N");
        tags.put("XMP-photoshop:City", "Como");

        final String text = ClipboardText.imageData(file, tags);

        assertTrue(text.startsWith("""
                GeoTagger
                Coordinates: 45.856203, 9.119572
                Altitude: 46.5
                Country code: IT
                Country: Italien
                State: Lombardei
                City: Torno
                Sublocation: \n
                ExifTool (saved file)
                GPS:GPSLatitude: 45 deg 51' 22.33" N
                XMP-photoshop:City: Como"""), text);
    }

    @Test
    void blockGivesAllSevenFields() {
        final Map<Field, Object> fields = ClipboardText.parse(ClipboardText.imageData(torno(), Map.of())).orElseThrow();

        // coordinates (latitude and longitude), altitude and the five place fields
        assertEquals(8, fields.size(), fields.toString());
        assertEquals(45.856203, (Double) fields.get(Field.LATITUDE), DELTA);
        assertEquals(9.119572, (Double) fields.get(Field.LONGITUDE), DELTA);
        assertEquals(46.5, fields.get(Field.ALTITUDE));
        assertEquals("IT", fields.get(Field.COUNTRY_CODE));
        assertEquals("Como", fields.get(Field.CITY));
        // empty in the block: deleted on paste
        assertTrue(fields.containsKey(Field.SUBLOCATION));
        assertEquals(null, fields.get(Field.SUBLOCATION));
    }

    @Test
    void blockWithoutCoordinatesGivesNothing() {
        // plan 9: pasting the data of a file without coordinates mustn't delete coordinates
        final MediaFile file = new MediaFile(Path.of("C:/fotos/c.jpg"), MediaType.IMAGE,
                new Snapshot(null, FileTime.fromMillis(0), Map.of(Field.CITY, "Meran")));

        assertEquals(Optional.empty(), ClipboardText.parse(ClipboardText.imageData(file, Map.of())));
    }

    @Test
    void plainCoordinatesInSeveralForms() {
        for (String text : List.of("45.535, 9.233", "45.535 9.233", " 45.535;9.233 ", "N45°32'6.00\"; E9°13'58.80\"")) {
            final Map<Field, Object> fields = ClipboardText.parse(text).orElseThrow(() -> new AssertionError(text));
            assertEquals(2, fields.size(), text);
            assertEquals(45.535, (Double) fields.get(Field.LATITUDE), DELTA, text);
            assertEquals(9.233, (Double) fields.get(Field.LONGITUDE), DELTA, text);
        }
    }

    @Test
    void decimalCommaOnlyWithoutCommaSeparator() {
        // plan 9: "45,535, 9,233" could be anything - better nothing than wrong coordinates
        assertEquals(45.535, (Double) ClipboardText.parse("45,535 9,233").orElseThrow().get(Field.LATITUDE), DELTA);
        assertEquals(9.233, (Double) ClipboardText.parse("45,535; 9,233").orElseThrow().get(Field.LONGITUDE), DELTA);
        assertEquals(Optional.empty(), ClipboardText.parse("45,535, 9,233"));
    }

    @Test
    void invisibleCharactersFromWebPages() {
        // plan 11: a BOM at the start, no-break spaces (also the narrow ones) as copied from web pages
        for (String text : List.of("﻿45.535, 9.233", "45.535, 9.233", "45.535 9.233", "45,535 9,233",
                "45.535, 9.233")) {
            final Map<Field, Object> fields = ClipboardText.parse(text).orElseThrow(() -> new AssertionError(text));
            assertEquals(45.535, (Double) fields.get(Field.LATITUDE), DELTA, text);
            assertEquals(9.233, (Double) fields.get(Field.LONGITUDE), DELTA, text);
        }
        assertTrue(ClipboardText.parse("﻿" + ClipboardText.imageData(torno(), Map.of())).isPresent());
    }

    @Test
    void problemNamesTheInvalidValue() {
        // plan 11: not "no coordinates" when the coordinates are there
        final String block = ClipboardText.imageData(torno(), Map.of()).replace("Altitude: 46.5", "Altitude: hoch");

        assertEquals(Optional.empty(), ClipboardText.parse(block));
        assertEquals("the image data block has an invalid value: Altitude", ClipboardText.problem(block));
        assertEquals("the clipboard has no coordinates", ClipboardText.problem("Hallo"));
        assertEquals("the clipboard has no coordinates", ClipboardText.problem(null));
    }

    @Test
    void otherTextGivesNothing() {
        // final review of plan 9: a single number with decimal comma isn't a pair - "46,5" isn't 46 / 5 in France
        for (String text : List.of("Hallo", "", "91, 10", "45.5", "1, 2, 3", "46,5", "48,137", "-33,5")) {
            assertEquals(Optional.empty(), ClipboardText.parse(text), text);
        }
    }
}
