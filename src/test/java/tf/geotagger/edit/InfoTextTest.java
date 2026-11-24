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

import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import tf.geotagger.model.PhotoInfo;
import static org.junit.jupiter.api.Assertions.assertEquals;

class InfoTextTest {
    private static PhotoInfo exposure(Double aperture, Double time, Integer iso, Double focal, Double focal35) {
        return new PhotoInfo(null, null, null, aperture, time, iso, focal, focal35, null, null, null, null);
    }

    @Test
    void cameraWithoutTheMakeTwice() {
        assertEquals("Canon EOS 70D", InfoText.camera("Canon", "Canon EOS 70D"));
        assertEquals("Canon EOS 70D", InfoText.camera("CANON", "Canon EOS 70D"));
        assertEquals("Google Pixel 11 Pro", InfoText.camera("Google", "Pixel 11 Pro"));
        assertEquals("Pixel 11 Pro", InfoText.camera(null, "Pixel 11 Pro"));
        assertEquals("Google", InfoText.camera("Google", null));
        // final review of plan 10: the make is longer than the brand at the start of the model
        assertEquals("NIKON D850", InfoText.camera("NIKON CORPORATION", "NIKON D850"));
        assertEquals("PENTAX K-3 II", InfoText.camera("PENTAX RICOH IMAGING", "PENTAX K-3 II"));
    }

    @Test
    void apertureWithOneDecimal() {
        assertEquals("f/7.1", InfoText.aperture(7.1));
        assertEquals("f/8", InfoText.aperture(8.0));
        assertEquals("f/1.7", InfoText.aperture(1.68));
    }

    @Test
    void apertureBelowOneWithTwoDecimals() {
        // plan 11: fast manual lenses - f/0.95 isn't f/1
        assertEquals("f/0.95", InfoText.aperture(0.95));
        assertEquals("f/0.9", InfoText.aperture(0.9));
    }

    @Test
    void fileSizeSwitchesUnitAt1024() {
        // plan 11: 1023.9 KB rounded is 1024 KB - that is 1.0 MB
        assertEquals("1.0 MB", InfoText.fileSize(1_048_500L));
        assertEquals("1023 KB", InfoText.fileSize(1_048_000L));
        assertEquals("1.00 GB", InfoText.fileSize(1_073_700_000L));
    }

    @Test
    void exposureTimeAsFractionOrDecimal() {
        assertEquals("1/3200 s", InfoText.exposureTime(0.0003125));
        assertEquals("1/4 s", InfoText.exposureTime(0.25));
        assertEquals("1/1020 s", InfoText.exposureTime(0.00098));
        assertEquals("0.3 s", InfoText.exposureTime(0.3));
        assertEquals("2 s", InfoText.exposureTime(2.0));
    }

    @Test
    void isoAsNumber() {
        assertEquals("3200", InfoText.iso(3200));
    }

    @Test
    void focalLengthWholeFromTenMillimeters() {
        assertEquals("400 mm", InfoText.focalLength(400.0));
        assertEquals("631 mm", InfoText.focalLength(630.73));
        assertEquals("6.9 mm", InfoText.focalLength(6.9));
        assertEquals("5 mm", InfoText.focalLength(5.0));
    }

    @Test
    void imageSizeWithTimesSign() {
        assertEquals("5472 × 3648", InfoText.imageSize(5472, 3648));
        assertEquals("", InfoText.imageSize(5472, null));
    }

    @Test
    void fileSizeLikeExplorer() {
        assertEquals("512 B", InfoText.fileSize(512L));
        assertEquals("900 KB", InfoText.fileSize(900L * 1024));
        assertEquals("26.0 MB", InfoText.fileSize(27_257_347L));
        assertEquals("1.25 GB", InfoText.fileSize(1_342_177_280L));
    }

    @Test
    void fileDateLikeTheCaptureTime() {
        final FileTime time = FileTime.from(LocalDateTime.of(2026, 9, 2, 9, 8, 0).toInstant(ZoneOffset.UTC));
        assertEquals("2026-09-02 11:08:00", InfoText.fileDate(time, ZoneId.of("Europe/Berlin")));
    }

    @Test
    void ratingAsStars() {
        assertEquals("★★★", InfoText.rating(3));
        assertEquals("★★★★★", InfoText.rating(5));
        assertEquals("Rejected", InfoText.rating(-1));
        assertEquals("", InfoText.rating(0));
    }

    @Test
    void exposureForThePopup() {
        assertEquals("1/3200 s, f/7.1, ISO 3200", InfoText.exposure(exposure(7.1, 0.0003125, 3200, null, null)));
        assertEquals("f/1.7", InfoText.exposure(exposure(1.68, null, null, null, null)));
        assertEquals("", InfoText.exposure(PhotoInfo.NONE));
    }

    @Test
    void focalLengthsForThePopup() {
        assertEquals("400 mm (35 mm: 631 mm)", InfoText.focalLengths(exposure(null, null, null, 400.0, 630.73)));
        assertEquals("37 mm", InfoText.focalLengths(exposure(null, null, null, 37.0, null)));
        assertEquals("", InfoText.focalLengths(exposure(null, null, null, null, 24.0)));
    }

    @Test
    void nullGivesEmptyText() {
        assertEquals("", InfoText.camera(null, null));
        assertEquals("", InfoText.aperture(null));
        assertEquals("", InfoText.exposureTime(null));
        assertEquals("", InfoText.iso(null));
        assertEquals("", InfoText.focalLength(null));
        assertEquals("", InfoText.imageSize(null, null));
        assertEquals("", InfoText.fileSize(null));
        assertEquals("", InfoText.fileDate(null, ZoneId.of("Europe/Berlin")));
        assertEquals("", InfoText.rating(null));
    }
}
