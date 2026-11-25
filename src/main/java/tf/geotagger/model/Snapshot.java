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

import java.nio.file.attribute.FileTime;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Values of a file as last read from disk. A missing field means "not set in the file".
 *
 * @param captureTime may be null if the file has no capture time
 * @param lastModified modification time of the file when it was read - used to detect changes from outside
 * @param values field values found in the file - copied, without null values
 * @param info camera, exposure and image data - only read, null means PhotoInfo.NONE (plan 10)
 * @param xmpValues values of the file's .xmp for fields the file doesn't have - offered as changes after loading,
 * empty for sidecar formats (their .xmp is in values) (plan 11); copied, without null values, null means empty
 * @param xmpConflicts fields in which the file and its .xmp both have a value and disagree - the file's value is kept,
 * the user is warned (plan 11b); null means none
 */
public record Snapshot(CaptureTime captureTime, FileTime lastModified, Map<Field, Object> values, PhotoInfo info,
        Map<Field, Object> xmpValues, Set<Field> xmpConflicts) {
    public Snapshot {
        Objects.requireNonNull(lastModified);
        info = info == null ? PhotoInfo.NONE : info;
        values = withoutNulls(values);
        xmpValues = withoutNulls(xmpValues == null ? Map.of() : xmpValues);
        xmpConflicts = xmpConflicts == null || xmpConflicts.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(xmpConflicts));
    }

    /**
     * Values without camera data and .xmp.
     *
     * @param captureTime may be null if the file has no capture time
     * @param lastModified modification time of the file when it was read
     * @param values field values found in the file
     */
    public Snapshot(CaptureTime captureTime, FileTime lastModified, Map<Field, Object> values) {
        this(captureTime, lastModified, values, PhotoInfo.NONE, Map.of(), Set.of());
    }

    /**
     * Values with camera data, without .xmp.
     *
     * @param captureTime may be null if the file has no capture time
     * @param lastModified modification time of the file when it was read
     * @param values field values found in the file
     * @param info camera, exposure and image data
     */
    public Snapshot(CaptureTime captureTime, FileTime lastModified, Map<Field, Object> values, PhotoInfo info) {
        this(captureTime, lastModified, values, info, Map.of(), Set.of());
    }

    private static Map<Field, Object> withoutNulls(Map<Field, Object> values) {
        final EnumMap<Field, Object> copy = new EnumMap<>(Field.class);
        values.forEach((field, value) -> {
            if (value != null) {
                copy.put(field, value);
            }
        });
        return Collections.unmodifiableMap(copy);
    }
}
