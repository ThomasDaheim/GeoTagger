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
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tf.geotagger.model.FileFilter.Change;
import tf.geotagger.model.FileFilter.Kind;
import tf.geotagger.model.FileFilter.Presence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileFilterTest {
    private static MediaFile file(String name, MediaType type, Map<Field, Object> values) {
        return new MediaFile(Path.of("C:/fotos/" + name), type, new Snapshot(null, FileTime.fromMillis(0), values));
    }

    private static final MediaFile COMPLETE = file("complete.jpg", MediaType.IMAGE,
            Map.of(Field.LATITUDE, 46.4, Field.LONGITUDE, 11.6, Field.ALTITUDE, 1200.0, Field.CITY, "Meran"));
    private static final MediaFile NO_PLACE = file("noplace.CR2", MediaType.IMAGE, Map.of(Field.LATITUDE, 46.4, Field.LONGITUDE, 11.6));
    private static final MediaFile EMPTY = file("empty.mov", MediaType.VIDEO, Map.of());

    @Test
    void allLetsEverythingPass() {
        assertTrue(FileFilter.all().test(COMPLETE) && FileFilter.all().test(NO_PLACE) && FileFilter.all().test(EMPTY));
    }

    @Test
    void groupsAreCombinedWithAnd() {
        // plan 7: like GeoSetter's filter menu - e.g. exactly the files "Find place" would look up
        final FileFilter forFindPlace = new FileFilter(Presence.WITH, Presence.WITHOUT, Presence.ANY, Change.ANY, Kind.ANY);
        assertFalse(forFindPlace.test(COMPLETE));
        assertTrue(forFindPlace.test(NO_PLACE));
        assertFalse(forFindPlace.test(EMPTY));
    }

    @Test
    void kindByExtension() {
        assertEquals(Kind.IMAGES, FileFilter.kindOf(COMPLETE));
        assertEquals(Kind.RAW, FileFilter.kindOf(NO_PLACE));
        assertEquals(Kind.VIDEOS, FileFilter.kindOf(EMPTY));
        assertEquals(Kind.RAW, FileFilter.kindOf(file("x.dng", MediaType.IMAGE, Map.of())));
    }

    @Test
    void statusIncludesPendingChanges() {
        final MediaFile changed = file("changed.jpg", MediaType.IMAGE, Map.of());
        changed.set(Field.CITY, "Bozen");
        final FileFilter onlyChanged = new FileFilter(Presence.ANY, Presence.ANY, Presence.ANY, Change.CHANGED, Kind.ANY);

        assertTrue(onlyChanged.test(changed));
        assertFalse(onlyChanged.test(COMPLETE));
        assertTrue(new FileFilter(Presence.ANY, Presence.ANY, Presence.ANY, Change.UNCHANGED, Kind.ANY).test(COMPLETE));
    }

    @Test
    void countsPerGroupAndValue() {
        final Map<String, Integer> counts = FileFilter.counts(List.of(COMPLETE, NO_PLACE, EMPTY));

        assertEquals(2, counts.get("coordinates.WITH"));
        assertEquals(1, counts.get("coordinates.WITHOUT"));
        assertEquals(2, counts.get("place.WITHOUT"));
        assertEquals(1, counts.get("altitude.WITH"));
        assertEquals(0, counts.get("status.CHANGED"));
        assertEquals(3, counts.get("status.UNCHANGED"));
        assertEquals(1, counts.get("kind.RAW"));
        assertEquals(1, counts.get("kind.VIDEOS"));
    }

    @Test
    void groupsSwitchThroughTheirValues() {
        FileFilter filter = FileFilter.all();
        filter = FilterGroup.COORDINATES.next(filter);
        assertEquals(Presence.WITHOUT, filter.coordinates());
        filter = FilterGroup.COORDINATES.next(filter);
        assertEquals(Presence.WITH, filter.coordinates());
        filter = FilterGroup.COORDINATES.next(filter);
        assertEquals(Presence.ANY, filter.coordinates());
        assertEquals(Kind.RAW, FilterGroup.KIND.next(FilterGroup.KIND.next(FileFilter.all())).kind());
        assertEquals(Change.UNCHANGED, FilterGroup.STATUS.next(FilterGroup.STATUS.next(FileFilter.all())).status());
    }

    @Test
    void textsForTheButtons() {
        assertEquals("Coordinates", FilterGroup.COORDINATES.text(FileFilter.all(), Map.of()));
        final FileFilter without = FilterGroup.COORDINATES.next(FileFilter.all());
        assertEquals("Without coordinates (773)", FilterGroup.COORDINATES.text(without, Map.of("coordinates.WITHOUT", 773)));
        assertEquals("File type", FilterGroup.KIND.text(FileFilter.all(), Map.of()));
        assertEquals("RAW (625)", FilterGroup.KIND.text(FilterGroup.KIND.next(FilterGroup.KIND.next(FileFilter.all())),
                Map.of("kind.RAW", 625)));
    }
}
