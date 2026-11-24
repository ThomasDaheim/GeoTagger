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

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tf.geotagger.model.Field;
import tf.geotagger.model.MediaFile;

/**
 * Texts for the clipboard - coordinates and image data to copy, and what pasting takes from a text (plan 9).
 */
public final class ClipboardText {
    private static final String HEADER = "GeoTagger";
    private static final String TAGS_HEADER = "ExifTool (saved file)";
    private static final String COORDINATES = "Coordinates";
    // the fields of the block after the coordinates, with their labels - the time zone belongs to the camera, not to
    // the place, and isn't part of it (plan 9)
    private static final Map<Field, String> LABELS = labels();
    // two numbers with a dot as decimal separator, separated by a comma - e.g. "45.535, 9.233" from Google Maps
    private static final Pattern DOT_DECIMALS = Pattern.compile("(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)");
    // one number with a decimal comma, e.g. "46,5" from the edit dialog - not a pair (final review of plan 9)
    private static final Pattern ONE_DECIMAL_COMMA = Pattern.compile("-?\\d+,\\d+");
    // no-break space, figure space, narrow no-break space (plan 11)
    private static final Pattern INVISIBLE_SPACES = Pattern.compile("[\\u00A0\\u2007\\u202F]");

    private ClipboardText() {
    }

    private static Map<Field, String> labels() {
        final Map<Field, String> labels = new EnumMap<>(Field.class);
        labels.put(Field.ALTITUDE, "Altitude");
        labels.put(Field.COUNTRY_CODE, "Country code");
        labels.put(Field.COUNTRY, "Country");
        labels.put(Field.STATE, "State");
        labels.put(Field.CITY, "City");
        labels.put(Field.SUBLOCATION, "Sublocation");
        return labels;
    }

    /**
     * @param latitude latitude in decimal degrees
     * @param longitude longitude in decimal degrees
     * @return e.g. "45.856203, 9.119572" - a form Google Maps understands
     */
    public static String coordinates(double latitude, double longitude) {
        return String.format(Locale.ROOT, "%.6f, %.6f", latitude, longitude);
    }

    /**
     * The image data to copy: first the block "GeoTagger" with the current values of the file (unsaved changes
     * included), then all tags of the saved file.
     *
     * @param file the file
     * @param tags its tags as ExifTool reports them, "Group:Tag" to value - empty without ExifTool
     * @return the text for the clipboard
     */
    public static String imageData(MediaFile file, Map<String, String> tags) {
        final StringBuilder text = new StringBuilder(HEADER).append('\n');
        text.append(COORDINATES).append(": ")
                .append(file.hasCoordinates() ? coordinates(file.latitude(), file.longitude()) : "").append('\n');
        LABELS.forEach((field, label) -> text.append(label).append(": ").append(FieldText.format(field, file.value(field))).append('\n'));
        text.append('\n').append(TAGS_HEADER);
        tags.forEach((tag, value) -> text.append('\n').append(tag).append(": ").append(value));
        return text.toString();
    }

    /**
     * What pasting takes from a text: from the block "GeoTagger" coordinates, altitude and the five place fields (an
     * empty value deletes the field), otherwise plain coordinates like "45.535, 9.233", "45,535 9,233" or
     * {@code N45°32'6.00"; E9°13'58.80"}.
     *
     * @param text text of the clipboard, may be null
     * @return the values to set - empty if the text has no coordinates
     */
    public static Optional<Map<Field, Object>> parse(String text) {
        final String clean = clean(text);
        if (clean.isBlank()) {
            return Optional.empty();
        }
        final List<String> lines = clean.strip().lines().toList();
        if (lines.get(0).trim().equals(HEADER)) {
            return block(lines);
        }
        return plainCoordinates(clean.trim());
    }

    // copied from web pages: a BOM at the start, no-break spaces - also the narrow ones (plan 11)
    private static String clean(String text) {
        return text == null ? "" : INVISIBLE_SPACES.matcher(text.replace("﻿", "")).replaceAll(" ");
    }

    /**
     * Why there is nothing to paste - for the status line (plan 11).
     *
     * @param text text of the clipboard, may be null
     * @return e.g. "the clipboard has no coordinates" or "the image data block has an invalid value: Altitude"
     */
    public static String problem(String text) {
        final List<String> lines = clean(text).strip().lines().toList();
        if (!lines.isEmpty() && lines.get(0).trim().equals(HEADER)) {
            final Map<String, String> values = blockValues(lines);
            if (plainCoordinates(values.getOrDefault(COORDINATES, "")).isPresent()) {
                for (Map.Entry<Field, String> label : LABELS.entrySet()) {
                    try {
                        FieldText.parse(label.getKey(), values.getOrDefault(label.getValue(), ""));
                    } catch (IllegalArgumentException ex) {
                        return "the image data block has an invalid value: " + label.getValue();
                    }
                }
            }
        }
        return "the clipboard has no coordinates";
    }

    // the lines of the block up to the first empty one
    private static Optional<Map<Field, Object>> block(List<String> lines) {
        final Map<String, String> values = blockValues(lines);
        final Optional<Map<Field, Object>> coordinates = plainCoordinates(values.getOrDefault(COORDINATES, ""));
        if (coordinates.isEmpty()) {
            // e.g. the data of a file without coordinates - nothing to paste, nothing deleted
            return Optional.empty();
        }
        final Map<Field, Object> fields = new EnumMap<>(coordinates.get());
        try {
            LABELS.forEach((field, label) -> fields.put(field, FieldText.parse(field, values.getOrDefault(label, ""))));
        } catch (IllegalArgumentException ex) {
            // e.g. an altitude edited into something else
            return Optional.empty();
        }
        return Optional.of(fields);
    }

    // label to value of the block's lines up to the first empty one
    private static Map<String, String> blockValues(List<String> lines) {
        final Map<String, String> values = new HashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            if (line.isBlank()) {
                break;
            }
            final int colon = line.indexOf(':');
            if (colon > 0) {
                values.put(line.substring(0, colon).trim(), line.substring(colon + 1).trim());
            }
        }
        return values;
    }

    // "45.535, 9.233", "45.535 9.233", "45.535;9.233", decimal commas without a comma between, degrees as in the list
    private static Optional<Map<Field, Object>> plainCoordinates(String text) {
        final String[] parts;
        final Matcher dots = DOT_DECIMALS.matcher(text);
        if (ONE_DECIMAL_COMMA.matcher(text).matches()) {
            return Optional.empty();
        } else if (text.contains(";")) {
            parts = text.split(";");
        } else if (dots.matches()) {
            parts = new String[] {dots.group(1), dots.group(2)};
        } else {
            parts = text.trim().split("\\s+");
        }
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return Optional.empty();
        }
        try {
            final Map<Field, Object> fields = new EnumMap<>(Field.class);
            fields.put(Field.LATITUDE, FieldText.parse(Field.LATITUDE, parts[0]));
            fields.put(Field.LONGITUDE, FieldText.parse(Field.LONGITUDE, parts[1]));
            return Optional.of(fields);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
