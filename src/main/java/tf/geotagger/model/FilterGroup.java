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

import java.util.List;
import java.util.Map;
import tf.geotagger.model.FileFilter.Change;
import tf.geotagger.model.FileFilter.Kind;
import tf.geotagger.model.FileFilter.Presence;

/**
 * The groups of the file filter - one button each in the filter bar, a click switches to the next value (plan 7).
 */
public enum FilterGroup {
    COORDINATES("coordinates", "Coordinates", List.<Enum<?>>of(Presence.values()), Map.of("WITHOUT", "Without coordinates", "WITH", "With coordinates")),
    PLACE("place", "Place", List.<Enum<?>>of(Presence.values()), Map.of("WITHOUT", "Without place", "WITH", "With place")),
    ALTITUDE("altitude", "Altitude", List.<Enum<?>>of(Presence.values()), Map.of("WITHOUT", "Without altitude", "WITH", "With altitude")),
    STATUS("status", "Status", List.<Enum<?>>of(Change.values()), Map.of("CHANGED", "Changed", "UNCHANGED", "Unchanged")),
    KIND("kind", "File type", List.<Enum<?>>of(Kind.values()), Map.of("IMAGES", "Images", "RAW", "RAW", "VIDEOS", "Videos"));

    private final String key;
    private final String label;
    private final List<Enum<?>> values;
    private final Map<String, String> texts;

    FilterGroup(String key, String label, List<Enum<?>> values, Map<String, String> texts) {
        this.key = key;
        this.label = label;
        this.values = values;
        this.texts = texts;
    }

    /**
     * @return short name, e.g. for the button ID "filter-coordinates" and the keys of FileFilter.counts()
     */
    public String key() {
        return key;
    }

    /**
     * @return the values in the order a click switches through them, ANY first
     */
    public List<Enum<?>> choices() {
        return values;
    }

    /**
     * @param filter a filter
     * @return the value of this group in it
     */
    public Enum<?> value(FileFilter filter) {
        return switch (this) {
            case COORDINATES -> filter.coordinates();
            case PLACE -> filter.place();
            case ALTITUDE -> filter.altitude();
            case STATUS -> filter.status();
            case KIND -> filter.kind();
        };
    }

    /**
     * @param filter a filter
     * @param value a value of this group
     * @return the filter with this value for this group
     */
    public FileFilter with(FileFilter filter, Enum<?> value) {
        return switch (this) {
            case COORDINATES -> new FileFilter((Presence) value, filter.place(), filter.altitude(), filter.status(), filter.kind());
            case PLACE -> new FileFilter(filter.coordinates(), (Presence) value, filter.altitude(), filter.status(), filter.kind());
            case ALTITUDE -> new FileFilter(filter.coordinates(), filter.place(), (Presence) value, filter.status(), filter.kind());
            case STATUS -> new FileFilter(filter.coordinates(), filter.place(), filter.altitude(), (Change) value, filter.kind());
            case KIND -> new FileFilter(filter.coordinates(), filter.place(), filter.altitude(), filter.status(), (Kind) value);
        };
    }

    /**
     * @param filter a filter
     * @return the filter with the next value of this group - after the last one ANY again
     */
    public FileFilter next(FileFilter filter) {
        final int index = values.indexOf(value(filter));
        return with(filter, values.get((index + 1) % values.size()));
    }

    /**
     * @param filter the current filter
     * @param counts see FileFilter.counts()
     * @return the text of the button: the name of the group for ANY, otherwise the value with its count, e.g.
     * "Without coordinates (773)"
     */
    public String text(FileFilter filter, Map<String, Integer> counts) {
        final Enum<?> value = value(filter);
        if ("ANY".equals(value.name())) {
            return label;
        }
        return texts.get(value.name()) + " (" + counts.getOrDefault(key + "." + value.name(), 0) + ")";
    }

    /**
     * @param filter the current filter
     * @return true if this group filters, i.e. isn't on ANY
     */
    public boolean isActive(FileFilter filter) {
        return !"ANY".equals(value(filter).name());
    }
}
