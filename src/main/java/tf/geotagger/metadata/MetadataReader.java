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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import tf.exiftool.ExifTool;
import tf.geo.LatLon;
import tf.geotagger.model.Field;
import tf.geotagger.model.MediaFile;
import tf.geotagger.model.PhotoInfo;
import tf.geotagger.model.Snapshot;

/**
 * Reads the metadata of many files with as few ExifTool calls as possible (chunks of CHUNK_SIZE files).
 * For SIDECAR files the values of an existing {@code <name>.xmp} take precedence over the values of the file itself.
 */
public class MetadataReader {
    // 50: the progress moves often enough not to look like hanging, the ExifTool calls stay few
    static final int CHUNK_SIZE = 50;
    // skips maker notes and trailers - none of the ReadTags is stored there; measured on 777 photos and videos of a
    // Canon EOS and a Pixel: 127 s without, 19.5 s with "-fast2", same values
    private static final List<String> READ_OPTIONS = List.of("-fast2");
    // the lens as ExifTool knows it from all sources incl. the maker notes, e.g. for a Canon without EXIF lens (plan 11)
    private static final String LENS_ID_TAG = "Composite:LensID";
    // an .xmp with coordinates this close to those of the file means the same position - more is a photo moved in
    // another program (final review of plan 11)
    static final double XMP_SAME_POSITION_METERS = 50;
    // altitudes of file and .xmp this close are the same - rounding of other programs (plan 11b)
    static final double XMP_SAME_ALTITUDE_METERS = 1;

    private final ExifTool exifTool;
    // null: only exifTool reads
    private final Supplier<ExifTool> extraProcess;
    private final int processes;

    public MetadataReader(ExifTool exifTool) {
        this(exifTool, null, 1);
    }

    /**
     * Reads with several ExifTool processes at once - ExifTool uses one CPU core only; measured on 777 files:
     * 19.3 s with 1, 10.3 s with 2, 6.4 s with 4 processes.
     *
     * @param exifTool shared ExifTool - reads as well
     * @param extraProcess creates the additional ExifTool processes - they exist only while a list of files is read
     * @param processes how many processes read at once, exifTool included (1 = no additional ones)
     */
    public MetadataReader(ExifTool exifTool, Supplier<ExifTool> extraProcess, int processes) {
        this.exifTool = Objects.requireNonNull(exifTool);
        this.extraProcess = extraProcess;
        this.processes = Math.max(1, processes);
    }

    public List<MediaFile> read(List<Path> files) {
        return read(files, count -> {});
    }

    /**
     * The zone the camera clock was set to, from the maker notes (Canon:TimeZone) - read on demand for the sync dialog,
     * because read() skips the maker notes with "-fast2" (plan 6).
     *
     * @param files files to look at - keep the list short, reading maker notes is slow
     * @return zone per file - files without one are left out
     */
    public Map<Path, ZoneOffset> makerZones(List<Path> files) {
        final Map<Path, ZoneOffset> zones = new LinkedHashMap<>();
        if (files.isEmpty()) {
            return zones;
        }
        final Map<Path, Map<String, Object>> entries = byPath(exifTool.readJson(files, List.of(MetadataParser.MAKER_ZONE_TAG), List.of()));
        for (Path file : files) {
            final ZoneOffset zone = MetadataParser.makerZone(entries.getOrDefault(key(file), Map.of()));
            if (zone != null) {
                zones.put(file, zone);
            }
        }
        return zones;
    }

    /**
     * Lens names from the maker notes - for files without a lens in EXIF or XMP (plan 11). Slow like makerZones(), it
     * runs in the background after loading.
     *
     * @param files files without lens
     * @param progress gets the number of files read so far after each chunk of CHUNK_SIZE files
     * @param cancelled asked before each chunk - true stops reading, e.g. because another folder was opened
     * @return lens name per file - files without one (or with "Unknown ...") are left out
     */
    public Map<Path, String> makerLenses(List<Path> files, IntConsumer progress, BooleanSupplier cancelled) {
        final Map<Path, String> lenses = new LinkedHashMap<>();
        if (files.isEmpty()) {
            return lenses;
        }
        // its own process if possible: preview, image info and saving share the main ExifTool, and a chunk of maker
        // notes takes seconds (final review of plan 11)
        final ExifTool tool = extraProcess != null ? extraProcess.get() : exifTool;
        try {
            int done = 0;
            for (int start = 0; start < files.size() && !cancelled.getAsBoolean(); start += CHUNK_SIZE) {
                final List<Path> chunk = files.subList(start, Math.min(start + CHUNK_SIZE, files.size()));
                // without -n: with it, LensID is a number; without -fast2: the maker notes are needed here
                final Map<Path, Map<String, Object>> entries = byPath(tool.readJson(chunk, List.of(LENS_ID_TAG), List.of(), false));
                for (Path file : chunk) {
                    final Object value = entries.getOrDefault(key(file), Map.of()).get(LENS_ID_TAG);
                    final String lens = value == null ? "" : value.toString().trim();
                    if (!lens.isEmpty() && !lens.startsWith("Unknown")) {
                        lenses.put(file, lens);
                    }
                }
                done += chunk.size();
                progress.accept(done);
            }
        } finally {
            if (tool != exifTool) {
                tool.close();
            }
        }
        return lenses;
    }

    /**
     * @param files files to read - files without a FormatProfile are ignored
     * @param progress gets the number of files read so far after each chunk
     * @return the read files in the order of files
     */
    public List<MediaFile> read(List<Path> files, IntConsumer progress) {
        final List<MediaFile> result = new ArrayList<>();
        return readChunked(files, chunk -> {
            result.addAll(chunk);
            progress.accept(result.size());
        });
    }

    /**
     * Reads chunk by chunk and hands each chunk over right away - e.g. to fill the file list while reading.
     *
     * @param files files to read - files without a FormatProfile are ignored
     * @param chunkRead gets the files of each chunk once it is read, in the order of files (called on a reading thread)
     * @return the read files in the order of files
     */
    public List<MediaFile> readChunked(List<Path> files, Consumer<List<MediaFile>> chunkRead) {
        final List<Path> supported = files.stream().filter(file -> FormatProfile.of(file).isPresent()).toList();
        final List<List<Path>> chunks = new ArrayList<>();
        for (int start = 0; start < supported.size(); start += CHUNK_SIZE) {
            chunks.add(supported.subList(start, Math.min(start + CHUNK_SIZE, supported.size())));
        }
        final OrderedChunks ordered = new OrderedChunks(chunks.size(), chunkRead);
        final int workers = extraProcess == null ? 1 : Math.min(processes, chunks.size());
        if (workers <= 1) {
            for (int index = 0; index < chunks.size(); index++) {
                ordered.done(index, readChunk(exifTool, chunks.get(index)));
            }
            return ordered.result();
        }
        return readParallel(chunks, workers, ordered);
    }

    // each worker has its own ExifTool and takes the next chunk until none is left
    private List<MediaFile> readParallel(List<List<Path>> chunks, int workers, OrderedChunks ordered) {
        final List<ExifTool> extras = new ArrayList<>();
        final ExecutorService pool = Executors.newFixedThreadPool(workers, runnable -> {
            final Thread thread = new Thread(runnable, "GeoTagger-read");
            thread.setDaemon(true);
            return thread;
        });
        try {
            final List<ExifTool> tools = new ArrayList<>(List.of(exifTool));
            for (int i = 1; i < workers; i++) {
                final ExifTool extra = extraProcess.get();
                extras.add(extra);
                tools.add(extra);
            }
            final AtomicInteger nextChunk = new AtomicInteger();
            final List<Future<?>> running = new ArrayList<>();
            for (ExifTool tool : tools) {
                running.add(pool.submit(() -> {
                    int index;
                    while ((index = nextChunk.getAndIncrement()) < chunks.size()) {
                        ordered.done(index, readChunk(tool, chunks.get(index)));
                    }
                    return null;
                }));
            }
            for (Future<?> worker : running) {
                worker.get();
            }
            return ordered.result();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Reading was interrupted", ex);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException(ex.getCause());
        } finally {
            pool.shutdownNow();
            extras.forEach(ExifTool::close);
        }
    }

    /**
     * Collects chunks read in any order and hands them over in the order of the files.
     */
    private static final class OrderedChunks {
        private final List<List<MediaFile>> chunks;
        private final Consumer<List<MediaFile>> chunkRead;
        private final List<MediaFile> result = new ArrayList<>();
        private int next = 0;

        OrderedChunks(int count, Consumer<List<MediaFile>> chunkRead) {
            this.chunks = new ArrayList<>(Collections.nCopies(count, null));
            this.chunkRead = chunkRead;
        }

        synchronized void done(int index, List<MediaFile> chunk) {
            chunks.set(index, chunk);
            while (next < chunks.size() && chunks.get(next) != null) {
                result.addAll(chunks.get(next));
                chunkRead.accept(List.copyOf(chunks.get(next)));
                next++;
            }
        }

        synchronized List<MediaFile> result() {
            return new ArrayList<>(result);
        }
    }

    private List<MediaFile> readChunk(ExifTool tool, List<Path> chunk) {
        final Map<Path, Map<String, Object>> entries = byPath(tool.readJson(chunk, ReadTag.keys(), READ_OPTIONS));
        // plan 11: the .xmp of every file - for sidecar formats the one GeoTagger writes, for the others the more
        // specific of those other programs write
        final Map<Path, Path> xmpFiles = new HashMap<>();
        for (Path file : chunk) {
            xmpFileOf(file).ifPresent(xmp -> xmpFiles.put(file, xmp));
        }
        final Map<Path, Map<String, Object>> xmpEntries = byPath(tool.readJson(List.copyOf(xmpFiles.values()), ReadTag.keys(), READ_OPTIONS));

        final List<MediaFile> files = new ArrayList<>(chunk.size());
        for (Path file : chunk) {
            final FormatProfile profile = FormatProfile.of(file).orElseThrow();
            final Map<String, Object> entry = entries.getOrDefault(key(file), Map.of());
            final Map<String, Object> xmpEntry = xmpFiles.containsKey(file)
                    ? xmpEntries.getOrDefault(key(xmpFiles.get(file)), Map.of()) : Map.of();
            final Map<Field, Object> values = new EnumMap<>(Field.class);
            values.putAll(MetadataParser.values(entry));
            final Map<Field, Object> xmpValues = MetadataParser.values(xmpEntry);
            final PhotoInfo xmpInfo = MetadataParser.photoInfo(xmpEntry);
            PhotoInfo info = MetadataParser.photoInfo(entry).withGapsFrom(xmpInfo);
            final Map<Field, Object> offered;
            final Set<Field> conflicts;
            if (profile == FormatProfile.SIDECAR) {
                // the .xmp is the only store of these formats - it wins, also with its rating (plan 10)
                values.putAll(xmpValues);
                if (xmpInfo.rating() != null) {
                    info = info.withRating(xmpInfo.rating());
                }
                offered = Map.of();
                conflicts = Set.of();
            } else {
                offered = missingValues(values, xmpValues);
                conflicts = conflicts(values, xmpValues);
            }
            final Snapshot snapshot = new Snapshot(MetadataParser.captureTime(entry), lastModified(file), values, info, offered, conflicts);
            files.add(new MediaFile(file, profile.mediaType(), snapshot));
        }
        return files;
    }

    /**
     * Where file and .xmp disagree (plan 11b, I4 of the review of plan 11): coordinates more than
     * XMP_SAME_POSITION_METERS apart, altitudes more than XMP_SAME_ALTITUDE_METERS apart, place fields that differ other
     * than in case. The file's values are kept, the user is warned.
     *
     * @param file values of the file itself
     * @param xmp values of its .xmp
     * @return the fields in which both have a value and disagree
     */
    private static Set<Field> conflicts(Map<Field, Object> file, Map<Field, Object> xmp) {
        final Set<Field> conflicts = EnumSet.noneOf(Field.class);
        if (file.containsKey(Field.LATITUDE) && file.containsKey(Field.LONGITUDE) && xmp.containsKey(Field.LATITUDE)
                && xmp.containsKey(Field.LONGITUDE)
                && new LatLon((Double) file.get(Field.LATITUDE), (Double) file.get(Field.LONGITUDE)).distanceTo(
                        new LatLon((Double) xmp.get(Field.LATITUDE), (Double) xmp.get(Field.LONGITUDE))) > XMP_SAME_POSITION_METERS) {
            conflicts.add(Field.LATITUDE);
            conflicts.add(Field.LONGITUDE);
        }
        if (file.containsKey(Field.ALTITUDE) && xmp.containsKey(Field.ALTITUDE)
                && Math.abs((Double) file.get(Field.ALTITUDE) - (Double) xmp.get(Field.ALTITUDE)) > XMP_SAME_ALTITUDE_METERS) {
            conflicts.add(Field.ALTITUDE);
        }
        for (Field field : Field.PLACE_FIELDS) {
            if (file.containsKey(field) && xmp.containsKey(field) && !file.get(field).toString().equalsIgnoreCase(xmp.get(field).toString())) {
                conflicts.add(field);
            }
        }
        return conflicts;
    }

    private static Optional<Path> xmpFileOf(Path file) {
        final List<Path> candidates = FormatProfile.of(file).orElseThrow() == FormatProfile.SIDECAR
                ? List.of(FormatProfile.sidecarFor(file)) : FormatProfile.xmpFilesFor(file);
        return candidates.stream().filter(Files::isRegularFile).findFirst();
    }

    /**
     * The values of the .xmp for what the file doesn't have (plan 11): coordinates only if the file has none, the
     * altitude if it has none, the place only as a whole if the file has no place field - no place of two sources.
     * Altitude and place only if the .xmp means the same position: none of its own or within XMP_SAME_POSITION_METERS
     * of the file's - a photo moved in another program has the place of its new position there (final review of
     * plan 11). The time zone belongs to the camera and isn't taken.
     *
     * @param file values of the file itself
     * @param xmp values of its .xmp
     * @return the values of the .xmp to offer
     */
    private static Map<Field, Object> missingValues(Map<Field, Object> file, Map<Field, Object> xmp) {
        final Map<Field, Object> missing = new EnumMap<>(Field.class);
        final boolean fileHasPosition = file.containsKey(Field.LATITUDE) && file.containsKey(Field.LONGITUDE);
        final boolean xmpHasPosition = xmp.containsKey(Field.LATITUDE) && xmp.containsKey(Field.LONGITUDE);
        if (!file.containsKey(Field.LATITUDE) && !file.containsKey(Field.LONGITUDE) && xmpHasPosition) {
            missing.put(Field.LATITUDE, xmp.get(Field.LATITUDE));
            missing.put(Field.LONGITUDE, xmp.get(Field.LONGITUDE));
        }
        if (fileHasPosition && xmpHasPosition
                && new LatLon((Double) file.get(Field.LATITUDE), (Double) file.get(Field.LONGITUDE)).distanceTo(
                        new LatLon((Double) xmp.get(Field.LATITUDE), (Double) xmp.get(Field.LONGITUDE))) > XMP_SAME_POSITION_METERS) {
            return missing;
        }
        if (!file.containsKey(Field.ALTITUDE) && xmp.containsKey(Field.ALTITUDE)) {
            missing.put(Field.ALTITUDE, xmp.get(Field.ALTITUDE));
        }
        if (Field.PLACE_FIELDS.stream().noneMatch(file::containsKey)) {
            Field.PLACE_FIELDS.stream().filter(xmp::containsKey).forEach(field -> missing.put(field, xmp.get(field)));
        }
        return missing;
    }

    private static Map<Path, Map<String, Object>> byPath(List<Map<String, Object>> entries) {
        final Map<Path, Map<String, Object>> result = new HashMap<>();
        for (Map<String, Object> entry : entries) {
            final Object source = entry.get(ReadTag.SOURCE_FILE);
            if (source != null) {
                result.put(key(Path.of(source.toString())), entry);
            }
        }
        return result;
    }

    private static Path key(Path path) {
        return path.toAbsolutePath().normalize();
    }

    private static FileTime lastModified(Path file) {
        try {
            return Files.getLastModifiedTime(file);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
