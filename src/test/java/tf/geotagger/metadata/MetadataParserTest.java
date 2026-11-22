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
package tf.geotagger.metadata;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tf.geotagger.model.CaptureTime;
import tf.geotagger.model.Field;
import tf.geotagger.model.PhotoInfo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetadataParserTest {
    private static Map<String, Object> entry(Object... keysAndValues) {
        final Map<String, Object> entry = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            entry.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return entry;
    }

    @Test
    void compositeGpsHasPriorityOverXmp() {
        final Map<Field, Object> values = MetadataParser.values(entry(
                "Composite:GPSLatitude", 46.4071, "Composite:GPSLongitude", -11.5932, "Composite:GPSAltitude", -3.5,
                "XMP-exif:GPSLatitude", 1.0, "XMP-exif:GPSLongitude", 2.0));
        assertEquals(46.4071, values.get(Field.LATITUDE));
        assertEquals(-11.5932, values.get(Field.LONGITUDE));
        assertEquals(-3.5, values.get(Field.ALTITUDE));
    }

    @Test
    void xmpGpsIsUsedWithoutCompositeAndAltitudeRefIsApplied() {
        final Map<Field, Object> values = MetadataParser.values(entry(
                "XMP-exif:GPSLatitude", -33.5, "XMP-exif:GPSLongitude", "151.25",
                "XMP-exif:GPSAltitude", 12.5, "XMP-exif:GPSAltitudeRef", 1));
        assertEquals(-33.5, values.get(Field.LATITUDE));
        assertEquals(151.25, values.get(Field.LONGITUDE));
        assertEquals(-12.5, values.get(Field.ALTITUDE));
    }

    @Test
    void xmpPlaceHasPriorityOverIptc() {
        final Map<Field, Object> values = MetadataParser.values(entry(
                "XMP-photoshop:City", "Völs", "IPTC:City", "Voels",
                "IPTC:Country-PrimaryLocationCode", "IT", "IPTC:Country-PrimaryLocationName", "Italien",
                "IPTC:Province-State", "Südtirol", "IPTC:Sub-location", " Seiser Alm "));
        assertEquals("Völs", values.get(Field.CITY));
        assertEquals("IT", values.get(Field.COUNTRY_CODE));
        assertEquals("Italien", values.get(Field.COUNTRY));
        assertEquals("Südtirol", values.get(Field.STATE));
        assertEquals("Seiser Alm", values.get(Field.SUBLOCATION));
    }

    @Test
    void numericLookingTextIsKeptAsText() {
        assertEquals("1234", MetadataParser.values(entry("XMP-photoshop:City", 1234)).get(Field.CITY));
    }

    @Test
    void offsetIsParsedAndInvalidValuesAreIgnored() {
        assertEquals(ZoneOffset.ofHours(2), MetadataParser.values(entry("ExifIFD:OffsetTimeOriginal", "+02:00")).get(Field.TIME_OFFSET));
        final Map<Field, Object> invalid = MetadataParser.values(entry(
                "ExifIFD:OffsetTimeOriginal", "   ", "Composite:GPSLatitude", "n/a", "XMP-photoshop:City", ""));
        assertTrue(invalid.isEmpty(), invalid.toString());
    }

    @Test
    void captureTimeFromExifThenXmpThenQuickTime() {
        assertEquals(new CaptureTime(LocalDateTime.of(2026, 9, 2, 11, 8, 0), false),
                MetadataParser.captureTime(entry("ExifIFD:DateTimeOriginal", "2026:09:02 11:08:00",
                        "QuickTime:CreateDate", "2026:09:02 09:08:00")));
        assertEquals(new CaptureTime(LocalDateTime.of(2026, 9, 2, 11, 8, 0), false),
                MetadataParser.captureTime(entry("XMP-exif:DateTimeOriginal", "2026:09:02 11:08:00.123+02:00")));
        assertEquals(new CaptureTime(LocalDateTime.of(2026, 9, 2, 9, 8, 0), true),
                MetadataParser.captureTime(entry("QuickTime:CreateDate", "2026:09:02 09:08:00")));
    }

    @Test
    void canonTimeZoneInMinutes() {
        // -n gives minutes, daylight saving included (plan 6)
        assertEquals(ZoneOffset.ofHours(2), MetadataParser.makerZone(entry("Canon:TimeZone", 120)));
        assertEquals(ZoneOffset.ofHoursMinutes(-3, -30), MetadataParser.makerZone(entry("Canon:TimeZone", -210)));
    }

    @Test
    void implausibleCanonTimeZoneIsIgnored() {
        assertNull(MetadataParser.makerZone(entry("Canon:TimeZone", 5000)));
        assertNull(MetadataParser.makerZone(entry("Canon:TimeZone", "abc")));
        assertNull(MetadataParser.makerZone(entry("Canon:TimeZone", 90.5)));
        assertNull(MetadataParser.makerZone(entry()));
    }

    @Test
    void invalidCaptureTimeIsNull() {
        assertNull(MetadataParser.captureTime(entry("QuickTime:CreateDate", "0000:00:00 00:00:00")));
        assertNull(MetadataParser.captureTime(entry()));
    }

    @Test
    void photoInfoFromExifTags() {
        // plan 10: read with -fast2 like the other tags - the values of the EOS 70D sample
        final PhotoInfo info = MetadataParser.photoInfo(entry(
                "IFD0:Make", "Canon", "IFD0:Model", "Canon EOS 70D",
                "ExifIFD:LensModel", "TAMRON 18-400mm F/3.5-6.3 Di II VC HLD B028",
                "ExifIFD:FNumber", 7.1, "ExifIFD:ExposureTime", 0.0003125, "ExifIFD:ISO", 3200,
                "ExifIFD:FocalLength", 400, "Composite:FocalLength35efl", 630.73, "Composite:ScaleFactor35efl", 1.577,
                "Composite:ImageSize", "5472 3648", "XMP-xmp:Rating", 3, "System:FileSize", 27257347));

        assertEquals(new PhotoInfo("Canon", "Canon EOS 70D", "TAMRON 18-400mm F/3.5-6.3 Di II VC HLD B028", 7.1,
                0.0003125, 3200, 400.0, 630.73, 5472, 3648, 3, 27257347L), info);
    }

    @Test
    void videoMakeAndModelFromKeys() {
        final PhotoInfo info = MetadataParser.photoInfo(entry("Keys:Make", "Apple", "Keys:Model", "iPhone 15"));
        assertEquals("Apple", info.make());
        assertEquals("iPhone 15", info.model());
    }

    @Test
    void placeholderExposureValuesAreEmpty() {
        // plan 10: the Canon MOV has "undef" and ISO 0 - no "f/0" in the list
        final PhotoInfo info = MetadataParser.photoInfo(entry(
                "ExifIFD:FNumber", "undef", "ExifIFD:ExposureTime", "undef", "ExifIFD:ISO", 0, "ExifIFD:FocalLength", 0));
        assertNull(info.aperture());
        assertNull(info.exposureTime());
        assertNull(info.iso());
        assertNull(info.focalLength());
    }

    @Test
    void focalLength35NeedsACropFactor() {
        // without a known crop factor ExifTool's value is the real focal length
        assertNull(MetadataParser.photoInfo(entry("ExifIFD:FocalLength", 400, "Composite:FocalLength35efl", 400)).focalLength35());
        assertEquals(24.0, MetadataParser.photoInfo(entry("ExifIFD:FocalLengthIn35mmFormat", 24,
                "Composite:FocalLength35efl", 23.9, "Composite:ScaleFactor35efl", 3.47)).focalLength35());
    }

    @Test
    void imageSizeInBothForms() {
        for (String size : new String[] {"1920 1080", "1920x1080"}) {
            final PhotoInfo info = MetadataParser.photoInfo(entry("Composite:ImageSize", size));
            assertEquals(1920, info.width(), size);
            assertEquals(1080, info.height(), size);
        }
    }

    @Test
    void ratingIsKeptAsItIs() {
        assertEquals(-1, MetadataParser.photoInfo(entry("IFD0:Rating", -1)).rating());
        assertEquals(0, MetadataParser.photoInfo(entry("XMP-xmp:Rating", 0, "IFD0:Rating", 4)).rating());
        assertEquals(PhotoInfo.NONE, MetadataParser.photoInfo(entry()));
    }
}
