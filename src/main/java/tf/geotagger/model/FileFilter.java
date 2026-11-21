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

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The filter of the file list - groups combined with AND, like GeoSetter's filter menu (user decision 19.11.2026, plan
 * 7). ANY lets every file pass.
 *
 * @param coordinates with / without coordinates
 * @param place with / without place
 * @param altitude with / without altitude
 * @param status changed / unchanged (pending changes count)
 * @param kind images / RAW / videos
 */
public record FileFilter(Presence coordinates, Presence place, Presence altitude, Change status, Kind kind)
        implements Predicate<MediaFile> {

    /** with or without a value */
    public enum Presence {
        ANY, WITHOUT, WITH
    }

    /** changed or not */
    public enum Change {
        ANY, CHANGED, UNCHANGED
    }

    /** kind of file */
    public enum Kind {
        ANY, IMAGES, RAW, VIDEOS
    }

    // RAW formats by extension - the other images are "images"
    private static final Set<String> RAW_EXTENSIONS = Set.of("cr2", "cr3", "nef", "nrw", "arw", "sr2", "dng", "orf", "rw2",
            "raf", "pef", "srw");

    public FileFilter {
        Objects.requireNonNull(coordinates);
        Objects.requireNonNull(place);
        Objects.requireNonNull(altitude);
        Objects.requireNonNull(status);
        Objects.requireNonNull(kind);
    }

    /**
     * @return the filter letting every file pass
     */
    public static FileFilter all() {
        return new FileFilter(Presence.ANY, Presence.ANY, Presence.ANY, Change.ANY, Kind.ANY);
    }

    @Override
    public boolean test(MediaFile file) {
        return matches(coordinates, file.hasCoordinates()) && matches(place, file.hasPlace()) && matches(altitude, file.hasAltitude())
                && (status == Change.ANY || (status == Change.CHANGED) == file.isChanged())
                && (kind == Kind.ANY || kind == kindOf(file));
    }

    /**
     * @param file a file
     * @return IMAGES, RAW (by extension) or VIDEOS
     */
    public static Kind kindOf(MediaFile file) {
        if (file.mediaType() == MediaType.VIDEO) {
            return Kind.VIDEOS;
        }
        final String name = file.path().getFileName().toString();
        final int dot = name.lastIndexOf('.');
        return dot >= 0 && RAW_EXTENSIONS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT)) ? Kind.RAW : Kind.IMAGES;
    }

    /**
     * @param files files to count
     * @return per group and value other than ANY the number of files with it, each group on its own - keys like
     * "coordinates.WITH", see FilterGroup.key()
     */
    public static Map<String, Integer> counts(Collection<MediaFile> files) {
        final Map<String, Integer> counts = new LinkedHashMap<>();
        for (FilterGroup group : FilterGroup.values()) {
            for (Enum<?> value : group.choices()) {
                if (!"ANY".equals(value.name())) {
                    final FileFilter only = group.with(all(), value);
                    counts.put(group.key() + "." + value.name(), (int) files.stream().filter(only).count());
                }
            }
        }
        return counts;
    }

    private static boolean matches(Presence presence, boolean has) {
        return presence == Presence.ANY || (presence == Presence.WITH) == has;
    }
}
