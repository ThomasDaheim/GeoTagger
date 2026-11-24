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
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import tf.geotagger.model.PhotoInfo;

/**
 * Texts of the camera, exposure and file values for the columns of the file list and the image info popup (plan 10).
 * Every method gives "" for a missing value.
 */
public final class InfoText {
    private static final long KB = 1024;
    // like the capture time in the list
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private InfoText() {
    }

    /**
     * @param make maker of the camera
     * @param model model of the camera
     * @return e.g. "Canon EOS 70D" (not "Canon Canon EOS 70D"), "NIKON D850" (make "NIKON CORPORATION"),
     * "Google Pixel 11 Pro"
     */
    public static String camera(String make, String model) {
        if (model == null) {
            return make == null ? "" : make;
        }
        // the brand is the first word of the make: "NIKON CORPORATION" + "NIKON D850" (final review of plan 10)
        if (make == null || model.toLowerCase(Locale.ROOT).startsWith(make.strip().split("\\s+")[0].toLowerCase(Locale.ROOT))) {
            return model;
        }
        return make + " " + model;
    }

    /**
     * @param aperture f-number
     * @return e.g. "f/7.1", "f/8"
     */
    public static String aperture(Double aperture) {
        if (aperture == null) {
            return "";
        }
        // fast manual lenses: f/0.95 isn't f/1 (plan 11)
        return "f/" + (aperture < 1 ? withoutTrailingZeros(String.format(Locale.ROOT, "%.2f", aperture)) : oneDecimal(aperture));
    }

    /**
     * @param seconds exposure time
     * @return e.g. "1/3200 s", from 0.3 s on as decimal: "0.3 s", "2 s"
     */
    public static String exposureTime(Double seconds) {
        if (seconds == null) {
            return "";
        }
        // cameras show 1/4 s but 0.3 s
        final double reciprocal = 1 / seconds;
        return reciprocal >= 3.5 ? "1/" + Math.round(reciprocal) + " s" : oneDecimal(seconds) + " s";
    }

    /**
     * @param iso ISO speed
     * @return e.g. "3200"
     */
    public static String iso(Integer iso) {
        return iso == null ? "" : iso.toString();
    }

    /**
     * @param millimeters focal length
     * @return e.g. "400 mm", "6.9 mm"
     */
    public static String focalLength(Double millimeters) {
        if (millimeters == null) {
            return "";
        }
        return (millimeters >= 10 ? String.valueOf(Math.round(millimeters)) : oneDecimal(millimeters)) + " mm";
    }

    /**
     * @param width width in pixels
     * @param height height in pixels
     * @return e.g. "5472 × 3648" - "" if one is missing
     */
    public static String imageSize(Integer width, Integer height) {
        return width == null || height == null ? "" : width + " × " + height;
    }

    /**
     * @param bytes size of the file
     * @return 1024 based like Explorer, e.g. "512 B", "900 KB", "26.0 MB", "1.25 GB"
     */
    public static String fileSize(Long bytes) {
        if (bytes == null) {
            return "";
        }
        if (bytes < KB) {
            return bytes + " B";
        }
        // the next unit once the rounded number reaches 1024 - not "1024 KB" (plan 11)
        final long kilobytes = Math.round(bytes / (double) KB);
        if (kilobytes < KB) {
            return kilobytes + " KB";
        }
        final String megabytes = String.format(Locale.ROOT, "%.1f", bytes / (double) (KB * KB));
        if (Double.parseDouble(megabytes) < KB) {
            return megabytes + " MB";
        }
        return String.format(Locale.ROOT, "%.2f GB", bytes / (double) (KB * KB * KB));
    }

    /**
     * @param time e.g. the modification time of the file
     * @param zone zone to show the time in
     * @return e.g. "2026-09-02 11:08:00" like the capture time
     */
    public static String fileDate(FileTime time, ZoneId zone) {
        return time == null ? "" : DATE.format(time.toInstant().atZone(zone));
    }

    /**
     * @param rating -1 to 5
     * @return 1 to 5 stars, "Rejected" for -1, "" for 0
     */
    public static String rating(Integer rating) {
        if (rating == null) {
            return "";
        } else if (rating == -1) {
            return "Rejected";
        }
        return rating >= 1 && rating <= 5 ? "★".repeat(rating) : "";
    }

    /**
     * @param info data of a file
     * @return exposure time, aperture and ISO for the popup, e.g. "1/3200 s, f/7.1, ISO 3200"
     */
    public static String exposure(PhotoInfo info) {
        return Stream.of(exposureTime(info.exposureTime()), aperture(info.aperture()),
                info.iso() == null ? "" : "ISO " + info.iso())
                .filter(text -> !text.isEmpty()).collect(Collectors.joining(", "));
    }

    /**
     * @param info data of a file
     * @return focal length for the popup, e.g. "400 mm (35 mm: 631 mm)" or "37 mm"
     */
    public static String focalLengths(PhotoInfo info) {
        if (info.focalLength() == null) {
            return "";
        }
        final String focal = focalLength(info.focalLength());
        return info.focalLength35() == null ? focal : focal + " (35 mm: " + focalLength(info.focalLength35()) + ")";
    }

    // one decimal, without ".0": 7.1 -> "7.1", 8 -> "8"
    private static String oneDecimal(double value) {
        return withoutTrailingZeros(String.format(Locale.ROOT, "%.1f", value));
    }

    // "0.90" -> "0.9", "8.0" -> "8"
    private static String withoutTrailingZeros(String number) {
        return number.contains(".") ? number.replaceAll("0+$", "").replaceAll("\\.$", "") : number;
    }
}
