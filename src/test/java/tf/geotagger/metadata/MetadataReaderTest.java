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
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tf.exiftool.ExifTool;
import tf.geotagger.model.CaptureTime;
import tf.geotagger.model.Field;
import tf.geotagger.model.MediaFile;
import tf.geotagger.model.MediaType;
import tf.geotagger.model.PhotoInfo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetadataReaderTest {
    private static ExifTool exifTool;
    private static MetadataReader reader;

    @TempDir
    Path dir;

    @BeforeAll
    static void start() {
        exifTool = new ExifTool(ExifToolTestSupport.require());
        reader = new MetadataReader(exifTool);
    }

    @AfterAll
    static void stop() {
        if (exifTool != null) {
            exifTool.close();
        }
    }

    @Test
    void canonSampleHasItsCameraZone() {
        // plan 6: Canon:TimeZone 120 min (DaylightSavings 60, Paris) - the zone the EOS clock was set to
        final Path sample = Path.of("src/test/resources/samples/IMG_6046.CR2");
        Assumptions.assumeTrue(Files.isRegularFile(sample), "private sample files are not in the repo");

        assertEquals(Map.of(sample, ZoneOffset.ofHours(2)), reader.makerZones(List.of(sample)));
    }

    @Test
    void filesWithoutMakerZoneAreLeftOut() {
        final Path file = TestFiles.image(dir, "bild.jpg");
        assertTrue(reader.makerZones(List.of(file)).isEmpty());
    }

    @Test
    void readsGpsPlaceOffsetAndCaptureTime() {
        final Path file = TestFiles.image(dir, "bild.jpg");
        exifTool.execute(List.of("-overwrite_original",
                "-GPS:GPSLatitude#=46.4071", "-GPS:GPSLatitudeRef#=N",
                "-GPS:GPSLongitude#=11.5932", "-GPS:GPSLongitudeRef#=E",
                "-GPS:GPSAltitude#=1200", "-GPS:GPSAltitudeRef#=0",
                "-XMP-photoshop:City=Völs", "-ExifIFD:DateTimeOriginal=2026:09:02 11:08:00",
                "-ExifIFD:OffsetTimeOriginal=+02:00", file.toString()));

        final MediaFile media = reader.read(List.of(file)).get(0);

        assertEquals(MediaType.IMAGE, media.mediaType());
        assertEquals(46.4071, media.latitude(), 1e-6);
        assertEquals(11.5932, media.longitude(), 1e-6);
        assertEquals(1200.0, media.altitude(), 1e-6);
        assertEquals("Völs", media.text(Field.CITY));
        assertEquals(ZoneOffset.ofHours(2), media.timeOffset());
        assertEquals(new CaptureTime(LocalDateTime.of(2026, 9, 2, 11, 8, 0), false), media.captureTime());
        assertFalse(media.isChanged());
    }

    @Test
    void iptcIsUsedWhenXmpIsMissing() {
        final Path file = TestFiles.image(dir, "iptc.jpg");
        exifTool.execute(List.of("-overwrite_original", "-charset", "iptc=UTF8", "-IPTC:CodedCharacterSet=UTF8",
                "-IPTC:City=Brixen", file.toString()));
        assertEquals("Brixen", reader.read(List.of(file)).get(0).text(Field.CITY));
    }

    @Test
    void unsupportedFilesAreIgnored() throws IOException {
        final Path text = Files.writeString(dir.resolve("notiz.txt"), "x");
        final Path image = TestFiles.image(dir, "a.png");
        final List<MediaFile> files = reader.read(List.of(text, image));
        assertEquals(1, files.size());
        assertEquals(image, files.get(0).path());
    }

    @Test
    void unreadableFileIsStillListedWithoutValues() throws IOException {
        final Path broken = Files.write(dir.resolve("kaputt.jpg"), new byte[] {1, 2, 3, 4});
        final MediaFile media = reader.read(List.of(broken)).get(0);
        assertTrue(media.original().values().isEmpty());
        assertNull(media.captureTime());
    }

    @Test
    void readsInChunksKeepsOrderAndReportsProgress() throws IOException {
        final Path first = TestFiles.image(dir, "bild_000.jpg");
        final List<Path> files = new ArrayList<>(List.of(first));
        for (int i = 1; i < 105; i++) {
            files.add(Files.copy(first, dir.resolve(String.format("bild_%03d.jpg", i))));
        }
        final List<Integer> progress = new ArrayList<>();

        final List<MediaFile> media = reader.read(files, progress::add);

        assertEquals(105, media.size());
        assertEquals(files, media.stream().map(MediaFile::path).toList());
        // progress every 50 files - with 100 the status looked like hanging (user feedback)
        assertEquals(List.of(50, 100, 105), progress);
    }

    @Test
    void readsInParallelWithExtraProcessesInOrder() throws IOException {
        final Path first = TestFiles.image(dir, "bild_000.jpg");
        final List<Path> files = new ArrayList<>(List.of(first));
        for (int i = 1; i < 105; i++) {
            files.add(Files.copy(first, dir.resolve(String.format("bild_%03d.jpg", i))));
        }
        final AtomicInteger started = new AtomicInteger();
        final AtomicInteger closed = new AtomicInteger();
        // 3 processes: the shared one plus 2 extra ones, closed again after reading
        final MetadataReader parallel = new MetadataReader(exifTool, () -> {
            started.incrementAndGet();
            return new ExifTool(ExifToolTestSupport.require()) {
                @Override
                public synchronized void close() {
                    closed.incrementAndGet();
                    super.close();
                }
            };
        }, 3);
        final List<Integer> chunkSizes = new ArrayList<>();

        final List<MediaFile> media = parallel.readChunked(files, chunk -> chunkSizes.add(chunk.size()));

        assertEquals(files, media.stream().map(MediaFile::path).toList());
        // handed over in the order of the files, even if a later chunk is read first
        assertEquals(List.of(50, 50, 5), chunkSizes);
        assertEquals(2, started.get());
        assertEquals(2, closed.get());
    }

    @Test
    void singleChunkNeedsNoExtraProcess() throws IOException {
        final Path file = TestFiles.image(dir, "bild.jpg");
        final AtomicInteger started = new AtomicInteger();
        final MetadataReader parallel = new MetadataReader(exifTool, () -> {
            started.incrementAndGet();
            return new ExifTool(ExifToolTestSupport.require());
        }, 4);

        assertEquals(1, parallel.read(List.of(file)).size());
        assertEquals(0, started.get());
    }

    @Test
    void chunksAreHandedOverWhileReading() throws IOException {
        final Path first = TestFiles.image(dir, "bild_000.jpg");
        final List<Path> files = new ArrayList<>(List.of(first));
        for (int i = 1; i < 105; i++) {
            files.add(Files.copy(first, dir.resolve(String.format("bild_%03d.jpg", i))));
        }
        final List<Integer> chunkSizes = new ArrayList<>();

        final List<MediaFile> media = reader.readChunked(files, chunk -> chunkSizes.add(chunk.size()));

        assertEquals(List.of(50, 50, 5), chunkSizes);
        assertEquals(files, media.stream().map(MediaFile::path).toList());
    }

    @Test
    void sidecarValuesOverlayTheMediaFile() throws IOException {
        final Path video = Files.write(dir.resolve("clip.avi"), new byte[] {1, 2, 3, 4});
        exifTool.execute(List.of("-XMP-photoshop:City=Rom", "-XMP-exif:GPSLatitude#=41.9", "-o",
                dir.resolve("clip.xmp").toString()));

        final MediaFile media = reader.read(List.of(video)).get(0);

        assertEquals(MediaType.VIDEO, media.mediaType());
        assertEquals("Rom", media.text(Field.CITY));
        assertEquals(41.9, media.latitude(), 1e-6);
    }

    // an .xmp written by another program, e.g. Lightroom
    private void xmp(Path xmp, String... tags) {
        final List<String> arguments = new ArrayList<>(List.of(tags));
        arguments.addAll(List.of("-o", xmp.toString()));
        exifTool.execute(arguments);
    }

    @Test
    void xmpFillsMissingCoordinatesAndPlace() {
        // plan 11: the file has nothing - the values of the .xmp are offered, the original stays as it is in the file
        final Path file = TestFiles.image(dir, "bild.jpg");
        xmp(dir.resolve("bild.xmp"), "-XMP-exif:GPSLatitude#=46.5", "-XMP-exif:GPSLongitude#=11.5", "-XMP-photoshop:City=Meran");

        final MediaFile media = reader.read(List.of(file)).get(0);

        assertNull(media.latitude());
        assertEquals(Map.of(Field.LATITUDE, 46.5, Field.LONGITUDE, 11.5, Field.CITY, "Meran"), media.original().xmpValues());
    }

    @Test
    void fileValuesWinOverTheXmp() {
        final Path file = TestFiles.image(dir, "bild.jpg");
        exifTool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=48.1", "-GPS:GPSLatitudeRef#=N",
                "-GPS:GPSLongitude#=11.6", "-GPS:GPSLongitudeRef#=E", file.toString()));
        xmp(dir.resolve("bild.xmp"), "-XMP-exif:GPSLatitude#=46.5", "-XMP-exif:GPSLongitude#=11.5");

        final MediaFile media = reader.read(List.of(file)).get(0);

        assertEquals(48.1, media.latitude(), 1e-6);
        assertTrue(media.original().xmpValues().isEmpty());
    }

    @Test
    void placeIsTakenOnlyAsABlock() {
        // plan 11: no place of two sources - the file has a city, so the state of the .xmp isn't taken
        final Path file = TestFiles.image(dir, "bild.jpg");
        exifTool.execute(List.of("-overwrite_original", "-XMP-photoshop:City=Bozen", file.toString()));
        xmp(dir.resolve("bild.xmp"), "-XMP-photoshop:State=Südtirol");

        assertTrue(reader.read(List.of(file)).get(0).original().xmpValues().isEmpty());
    }

    @Test
    void darktableXmpWinsOverLightroom() {
        final Path file = TestFiles.image(dir, "bild.jpg");
        xmp(dir.resolve("bild.jpg.xmp"), "-XMP-photoshop:City=Meran");
        xmp(dir.resolve("bild.xmp"), "-XMP-photoshop:City=Rom");

        assertEquals("Meran", reader.read(List.of(file)).get(0).original().xmpValues().get(Field.CITY));
    }

    @Test
    void xmpRatingAndLensFillGaps() {
        final Path unrated = TestFiles.image(dir, "a.jpg");
        final Path rated = TestFiles.image(dir, "b.jpg");
        exifTool.execute(List.of("-overwrite_original", "-XMP-xmp:Rating=0", unrated.toString()));
        exifTool.execute(List.of("-overwrite_original", "-XMP-xmp:Rating=2", rated.toString()));
        xmp(dir.resolve("a.xmp"), "-XMP-xmp:Rating=4", "-XMP-exifEX:LensModel=Lens X");
        xmp(dir.resolve("b.xmp"), "-XMP-xmp:Rating=4");

        final List<MediaFile> media = reader.read(List.of(unrated, rated));

        assertEquals(4, media.get(0).info().rating());
        assertEquals("Lens X", media.get(0).info().lens());
        assertEquals(2, media.get(1).info().rating());
    }

    @Test
    void canonSampleLensFromTheMakerNotes() throws IOException {
        // plan 11: a copy without the lens in EXIF - the maker notes still know it
        final Path sample = Path.of("src/test/resources/samples/IMG_6046.CR2");
        Assumptions.assumeTrue(Files.isRegularFile(sample), "private sample files are not in the repo");
        final Path copy = Files.copy(sample, dir.resolve("copy.CR2"));
        exifTool.execute(List.of("-overwrite_original", "-ExifIFD:LensModel=", copy.toString()));

        final Map<Path, String> lenses = reader.makerLenses(List.of(copy), done -> {}, () -> false);

        assertEquals(Map.of(copy, "TAMRON 18-400mm F/3.5-6.3 Di II VC HLD B028"), lenses);
    }

    @Test
    void noLensNoEntry() {
        final Path file = TestFiles.image(dir, "bild.jpg");
        final List<Integer> progress = new ArrayList<>();

        assertTrue(reader.makerLenses(List.of(file), progress::add, () -> false).isEmpty());
        assertEquals(List.of(1), progress);
    }

    @Test
    void lensRunUsesItsOwnProcess() {
        // final review of plan 11: reading the maker notes takes seconds per chunk - preview, image info and saving
        // share the main ExifTool and mustn't wait for it
        final Path file = TestFiles.image(dir, "bild.jpg");
        final AtomicInteger sharedCalls = new AtomicInteger();
        final AtomicInteger started = new AtomicInteger();
        final AtomicInteger closed = new AtomicInteger();
        try (ExifTool shared = new ExifTool(ExifToolTestSupport.require()) {
            @Override
            public List<Map<String, Object>> readJson(List<Path> files, List<String> tags, List<String> options, boolean numeric) {
                sharedCalls.incrementAndGet();
                return super.readJson(files, tags, options, numeric);
            }
        }) {
            final MetadataReader withExtra = new MetadataReader(shared, () -> {
                started.incrementAndGet();
                return new ExifTool(ExifToolTestSupport.require()) {
                    @Override
                    public synchronized void close() {
                        closed.incrementAndGet();
                        super.close();
                    }
                };
            }, 4);

            withExtra.makerLenses(List.of(file), done -> {}, () -> false);
        }

        assertEquals(0, sharedCalls.get());
        assertEquals(1, started.get());
        assertEquals(1, closed.get());
    }

    @Test
    void xmpAltitudeAndPlaceOnlyWithMatchingCoordinates() {
        // final review of plan 11: the photo was moved in another program - the place of the .xmp belongs to its own
        // coordinates, not to those of the file
        final Path moved = TestFiles.image(dir, "moved.jpg");
        final Path same = TestFiles.image(dir, "same.jpg");
        for (Path file : List.of(moved, same)) {
            exifTool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=48.1", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.6", "-GPS:GPSLongitudeRef#=E", file.toString()));
        }
        xmp(dir.resolve("moved.xmp"), "-XMP-exif:GPSLatitude#=46.5", "-XMP-exif:GPSLongitude#=11.5",
                "-XMP-exif:GPSAltitude#=300", "-XMP-photoshop:City=Meran");
        // about 10 m away - the same place
        xmp(dir.resolve("same.xmp"), "-XMP-exif:GPSLatitude#=48.10009", "-XMP-exif:GPSLongitude#=11.6",
                "-XMP-exif:GPSAltitude#=520", "-XMP-photoshop:City=München");

        final List<MediaFile> media = reader.read(List.of(moved, same));

        assertTrue(media.get(0).original().xmpValues().isEmpty(), media.get(0).original().xmpValues().toString());
        assertEquals(Map.of(Field.ALTITUDE, 520.0, Field.CITY, "München"), media.get(1).original().xmpValues());
    }

    @Test
    void xmpConflictsAreReported() {
        // plan 11b (I4 of the review of plan 11): file and .xmp disagree - reported for a warning, the file's values stay
        final Path differ = TestFiles.image(dir, "differ.jpg");
        final Path agree = TestFiles.image(dir, "agree.jpg");
        for (Path file : List.of(differ, agree)) {
            exifTool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=48.1", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.6", "-GPS:GPSLongitudeRef#=E", "-GPS:GPSAltitude#=500", "-GPS:GPSAltitudeRef#=0",
                    "-XMP-photoshop:City=Bozen", file.toString()));
        }
        xmp(dir.resolve("differ.xmp"), "-XMP-exif:GPSLatitude#=46.5", "-XMP-exif:GPSLongitude#=11.5",
                "-XMP-exif:GPSAltitude#=520", "-XMP-photoshop:City=Meran");
        // within 50 m, within 1 m, city only in another case: the same
        xmp(dir.resolve("agree.xmp"), "-XMP-exif:GPSLatitude#=48.1001", "-XMP-exif:GPSLongitude#=11.6",
                "-XMP-exif:GPSAltitude#=500.4", "-XMP-photoshop:City=BOZEN");

        final List<MediaFile> media = reader.read(List.of(differ, agree));

        assertEquals(Set.of(Field.LATITUDE, Field.LONGITUDE, Field.ALTITUDE, Field.CITY), media.get(0).original().xmpConflicts());
        assertEquals(48.1, media.get(0).latitude(), 1e-6);
        assertTrue(media.get(1).original().xmpConflicts().isEmpty());
    }

    @Test
    void lensRunStopsBetweenChunks() throws IOException {
        // plan 11: another folder was opened - the rest of the old one isn't read anymore
        final List<Path> files = new ArrayList<>();
        for (int i = 0; i < MetadataReader.CHUNK_SIZE + 5; i++) {
            files.add(TestFiles.image(dir, "img" + i + ".jpg"));
        }
        final List<Integer> progress = new ArrayList<>();

        reader.makerLenses(files, progress::add, () -> !progress.isEmpty());

        assertEquals(List.of(MetadataReader.CHUNK_SIZE), progress);
    }

    @Test
    void sidecarCameraDataFillOnlyGaps() throws IOException {
        // plan 11: also for sidecar formats the .xmp fills what the file doesn't have
        final Path video = Files.write(dir.resolve("clip.avi"), new byte[] {1, 2, 3, 4});
        xmp(dir.resolve("clip.xmp"), "-XMP-exifEX:LensModel=Lens X", "-XMP-xmp:Rating=3");

        final PhotoInfo info = reader.read(List.of(video)).get(0).info();

        assertEquals("Lens X", info.lens());
        assertEquals(3, info.rating());
    }

    @Test
    void readsCameraData() throws IOException {
        final Path file = TestFiles.image(dir, "kamera.jpg");
        exifTool.execute(List.of("-overwrite_original", "-IFD0:Make=Canon", "-IFD0:Model=Canon EOS 70D",
                "-ExifIFD:FNumber#=7.1", "-ExifIFD:ExposureTime#=0.0003125", "-ExifIFD:ISO#=1600",
                "-ExifIFD:FocalLength#=50", "-XMP-xmp:Rating=4", file.toString()));

        final PhotoInfo info = reader.read(List.of(file)).get(0).info();

        assertEquals("Canon", info.make());
        assertEquals("Canon EOS 70D", info.model());
        assertEquals(7.1, info.aperture(), 1e-9);
        assertEquals(0.0003125, info.exposureTime(), 1e-9);
        assertEquals(1600, info.iso());
        assertEquals(50.0, info.focalLength(), 1e-9);
        assertEquals(4, info.rating());
        assertEquals(Files.size(file), info.fileSize());
        assertNotNull(info.width());
        assertNotNull(info.height());
    }

    @Test
    void sidecarRatingWins() throws IOException {
        // plan 10: the camera data come from the file itself, the rating from the .xmp
        final Path video = Files.write(dir.resolve("clip.avi"), new byte[] {1, 2, 3, 4});
        exifTool.execute(List.of("-XMP-xmp:Rating=5", "-o", dir.resolve("clip.xmp").toString()));

        assertEquals(5, reader.read(List.of(video)).get(0).info().rating());
    }

    @Test
    void readsTheCameraDataOfTheSamples() {
        final Path cr2 = Path.of("src/test/resources/samples/IMG_6046.CR2");
        final Path mov = Path.of("src/test/resources/samples/MVI_5881.MOV");
        Assumptions.assumeTrue(Files.isRegularFile(cr2) && Files.isRegularFile(mov), "private sample files are not in the repo");

        final List<MediaFile> media = reader.read(List.of(cr2, mov));

        final PhotoInfo photo = media.get(0).info();
        assertEquals("Canon", photo.make());
        assertEquals("Canon EOS 70D", photo.model());
        assertEquals("TAMRON 18-400mm F/3.5-6.3 Di II VC HLD B028", photo.lens());
        assertEquals(7.1, photo.aperture(), 1e-9);
        assertEquals(0.0003125, photo.exposureTime(), 1e-9);
        assertEquals(3200, photo.iso());
        assertEquals(400.0, photo.focalLength(), 1e-9);
        assertEquals(630.7, photo.focalLength35(), 0.5);
        assertEquals(5472, photo.width());
        assertEquals(3648, photo.height());
        final PhotoInfo video = media.get(1).info();
        assertEquals("Canon EOS 70D", video.model());
        assertNull(video.aperture());
        assertNull(video.exposureTime());
        assertNull(video.iso());
        assertEquals(37.0, video.focalLength(), 1e-9);
        assertEquals(1920, video.width());
        assertEquals(1080, video.height());
    }
}
