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
package tf.geotagger.model;

import java.nio.file.Path;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * One photo or video: the values last read from disk plus the changes that are not saved yet.
 * Shown values are the pending ones where present, otherwise the original ones.
 */
public final class MediaFile {
    private final Path path;
    private final MediaType mediaType;
    private Snapshot original;
    // a null value means "delete this field on save" - EnumMap allows null values
    private final EnumMap<Field, Object> pending = new EnumMap<>(Field.class);

    public MediaFile(Path path, MediaType mediaType, Snapshot original) {
        this.path = Objects.requireNonNull(path);
        this.mediaType = Objects.requireNonNull(mediaType);
        this.original = Objects.requireNonNull(original);
    }

    public Path path() {
        return path;
    }

    public MediaType mediaType() {
        return mediaType;
    }

    public Snapshot original() {
        return original;
    }

    public CaptureTime captureTime() {
        return original.captureTime();
    }

    /**
     * @return camera, exposure and image data as last read from disk - they have no pending changes (plan 10)
     */
    public PhotoInfo info() {
        return original.info();
    }

    /**
     * The lens name read later from the maker notes (plan 11) - pending changes stay.
     *
     * @param lens the lens name
     */
    public void setLens(String lens) {
        original = new Snapshot(original.captureTime(), original.lastModified(), original.values(),
                original.info().withLens(lens), original.xmpValues(), original.xmpConflicts());
    }

    public Object value(Field field) {
        return pending.containsKey(field) ? pending.get(field) : original.values().get(field);
    }

    public Double latitude() {
        return (Double) value(Field.LATITUDE);
    }

    public Double longitude() {
        return (Double) value(Field.LONGITUDE);
    }

    public Double altitude() {
        return (Double) value(Field.ALTITUDE);
    }

    public String text(Field field) {
        return (String) value(field);
    }

    public ZoneOffset timeOffset() {
        return (ZoneOffset) value(Field.TIME_OFFSET);
    }

    /**
     * Sets a value as pending change - null deletes the field on save.
     * Setting the original value again removes the pending change.
     *
     * @param field field to set
     * @param value new value of the field's type, null to delete the field
     */
    public void set(Field field, Object value) {
        final Object normalized = normalize(field, value);
        if (Objects.equals(normalized, original.values().get(field))) {
            pending.remove(field);
        } else {
            pending.put(field, normalized);
        }
    }

    public Map<Field, Object> pendingChanges() {
        return Collections.unmodifiableMap(new EnumMap<>(pending));
    }

    public boolean isChanged() {
        return !pending.isEmpty();
    }

    public boolean hasCoordinates() {
        return latitude() != null && longitude() != null;
    }

    public boolean hasAltitude() {
        return altitude() != null;
    }

    public boolean hasPlace() {
        return Field.PLACE_FIELDS.stream().anyMatch(field -> value(field) != null);
    }

    public void discardChanges() {
        pending.clear();
    }

    /**
     * After saving: the file was read again, the pending changes are now part of the original.
     *
     * @param fresh values as read from the file after saving
     */
    public void replaceOriginal(Snapshot fresh) {
        Objects.requireNonNull(fresh);
        // read with -fast2 the lens of the maker notes is missing - GeoTagger never writes it, so it is still right (plan 11)
        final String lens = original.info().lens();
        original = fresh.info().lens() != null || lens == null ? fresh
                : new Snapshot(fresh.captureTime(), fresh.lastModified(), fresh.values(), fresh.info().withLens(lens), fresh.xmpValues(), fresh.xmpConflicts());
        pending.clear();
    }

    private static Object normalize(Field field, Object value) {
        if (value == null) {
            return null;
        }
        if (!field.type().isInstance(value)) {
            throw new IllegalArgumentException(field + " expects " + field.type().getSimpleName()
                    + " but got " + value.getClass().getSimpleName());
        }
        if (value instanceof String text) {
            // ExifTool gets one argument per line - no line breaks in values
            final String clean = text.replaceAll("[\\r\\n]+", " ").trim();
            return clean.isEmpty() ? null : clean;
        }
        return value;
    }

    @Override
    public String toString() {
        return path.toString();
    }
}
