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
package tf.geotagger.main;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.framework.junit5.Stop;
import org.testfx.util.WaitForAsyncUtils;
import tf.exiftool.ExifTool;
import tf.geo.service.FileNotOnServerException;
import tf.geo.service.SrtmDownloader;
import tf.geo.service.SrtmElevationProvider;
import tf.geo.service.SrtmFormat;
import tf.geo.service.SrtmInterpolation;
import tf.geotagger.enrich.AltitudeEnricher;
import tf.geotagger.enrich.AltitudeSource;
import tf.geotagger.enrich.FakeElevationProvider;
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.metadata.TestFiles;
import tf.geotagger.model.MediaFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI tests of "Find altitude" - SRTM tile made up in a temporary folder, fakes for openrouteservice and the download,
 * no network.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerAltitudeUiTest {
    private static final String TILE = "N46E011";
    // the made up tile has this altitude everywhere
    private static final double TILE_ALTITUDE = 1000.0;
    private static final double ORS_ALTITUDE = 262.0;
    private static final String ESA = "https://step.esa.int/auxdata/dem/SRTMGL1/";

    private static Path exifTool;

    @TempDir
    Path dir;
    @TempDir
    Path srtmFolder;

    private GeoTaggerManager manager;
    private GeoTagger controller;
    private final FakeElevationProvider ors = new FakeElevationProvider("ORS", position -> OptionalDouble.of(ORS_ALTITUDE));
    // the SRTM1 tile of a download has this altitude everywhere
    private static final double SRTM1_ALTITUDE = 1200.0;

    // all tiles of each question, and the tiles there only as SRTM3
    private final List<List<String>> questions = new ArrayList<>();
    private final List<List<String>> upgrades = new ArrayList<>();
    private final List<URI> downloads = new ArrayList<>();
    private boolean answer = true;
    // false: the download contains no tile, like an HTML page instead of a zip
    private boolean downloadHasTile = true;
    // true: the download brings an SRTM1 tile from ESA, false an SRTM3 block
    private boolean downloadSrtm1 = false;
    // true: the download fails
    private boolean downloadFails = false;
    // true: ESA answers with 404 - it has no SRTM1 tile there
    private boolean notAtEsa = false;

    @BeforeAll
    static void requireExifTool() {
        // without ExifTool GeoTagger would show a modal "ExifTool not found" - skip instead
        exifTool = ExifToolTestSupport.require();
    }

    @Start
    void start(Stage stage) throws IOException {
        UiTestSupport.preparePreferences(exifTool);
        GeoTaggerPreferences.SRTM_FOLDER.put(srtmFolder.toString());
        GeoTaggerPreferences.SRTM_INTERPOLATION.put(SrtmInterpolation.NEAREST);
        // the tests below plan 7 work with SRTM3 blocks - the default is SRTM1 since then
        GeoTaggerPreferences.SRTM_DOWNLOAD_FORMAT.put(SrtmFormat.SRTM3);
        manager = UiTestSupport.start(stage);
        controller = manager.controller();
        controller.setAltitudeServices(
                () -> new AltitudeEnricher(new SrtmElevationProvider(srtmFolder, SrtmInterpolation.NEAREST), ors,
                        AltitudeSource.SRTM_FIRST, duration -> { }, Duration.ZERO),
                tiles -> {
                    questions.add(tiles.all());
                    upgrades.add(tiles.upgrades());
                    return answer;
                },
                new SrtmDownloader((source, target) -> {
                    downloads.add(source);
                    if (downloadFails) {
                        throw new IOException("Download of " + source + " failed (HTTP 503)");
                    }
                    if (notAtEsa && source.toString().startsWith(ESA)) {
                        throw new FileNotOnServerException(source);
                    }
                    try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
                        if (downloadSrtm1) {
                            zip.putNextEntry(new ZipEntry(TILE + ".SRTMGL1.hgt"));
                            writeTile(zip, 3601, SRTM1_ALTITUDE);
                        } else {
                            zip.putNextEntry(new ZipEntry(downloadHasTile ? "L32/" + TILE + ".hgt" : "L32/readme.txt"));
                            writeTile(zip, 1201, TILE_ALTITUDE);
                        }
                        zip.closeEntry();
                    }
                }));
    }

    @Stop
    void stop() {
        manager.stop();
    }

    // SRTM tile (size x size big endian values) with the same altitude everywhere
    private static void writeTile(OutputStream out, int size, double altitude) throws IOException {
        final ByteBuffer buffer = ByteBuffer.allocate(size * size * 2);
        while (buffer.hasRemaining()) {
            buffer.putShort((short) altitude);
        }
        out.write(buffer.array());
    }

    // SRTM3 tile with TILE_ALTITUDE
    private static void writeTile(OutputStream out) throws IOException {
        writeTile(out, 1201, TILE_ALTITUDE);
    }

    private void tileInFolder() throws IOException {
        try (OutputStream out = Files.newOutputStream(srtmFolder.resolve(TILE + ".hgt"))) {
            writeTile(out);
        }
    }

    // a.jpg with coordinates and without altitude, b.jpg with coordinates and altitude 100 m, c.jpg without coordinates
    private void loadImages(FxRobot robot) throws TimeoutException {
        final Path a = TestFiles.image(dir, "a.jpg");
        final Path b = TestFiles.image(dir, "b.jpg");
        TestFiles.image(dir, "c.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.5", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", a.toString()));
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.6", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.6", "-GPS:GPSLongitudeRef#=E", "-GPS:GPSAltitude#=100", "-GPS:GPSAltitudeRef#=0",
                    b.toString()));
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
    }

    private static TableView<MediaFile> table(FxRobot robot) {
        return robot.lookup("#mediaTable").queryTableView();
    }

    // presses a button without the mouse - a click got lost now and then while the PC was in use (plan 7); a disabled
    // button fails the test instead of passing unnoticed
    private static void press(FxRobot robot, String id) {
        final Button button = robot.lookup(id).queryButton();
        assertFalse(button.isDisabled(), id + " is disabled");
        robot.interact(button::fire);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static MediaFile fileNamed(FxRobot robot, String name) {
        return table(robot).getItems().stream()
                .filter(file -> file.path().getFileName().toString().equals(name))
                .findFirst().orElseThrow();
    }

    private static void selectOnly(FxRobot robot, String... names) {
        final TableView<MediaFile> table = table(robot);
        robot.interact(() -> {
            table.getSelectionModel().clearSelection();
            for (String name : names) {
                table.getSelectionModel().select(fileNamed(robot, name));
            }
        });
    }

    private void findAltitudes(FxRobot robot) throws TimeoutException {
        press(robot, "#findAltitudeButton");
        UiTestSupport.waitUntilIdle(controller);
    }

    private static String status(FxRobot robot) {
        return robot.lookup("#statusLabel").queryAs(Label.class).getText();
    }

    @Test
    void findAltitudeFillsListedFilesWithoutAltitude(FxRobot robot) throws TimeoutException, IOException {
        tileInFolder();
        loadImages(robot);
        selectOnly(robot);

        findAltitudes(robot);

        final MediaFile a = fileNamed(robot, "a.jpg");
        assertEquals(TILE_ALTITUDE, a.altitude());
        assertEquals(100.0, fileNamed(robot, "b.jpg").altitude());
        assertFalse(fileNamed(robot, "c.jpg").isChanged());
        assertTrue(questions.isEmpty());
        assertTrue(ors.calls().isEmpty());
        assertEquals("Altitude found for 1 file", status(robot));

        // one undo step for the whole run
        press(robot, "#undoButton");
        assertNull(a.altitude());
        assertTrue(robot.lookup("#undoButton").queryButton().isDisabled());
    }

    @Test
    void findAltitudeOverwritesSelectedFiles(FxRobot robot) throws TimeoutException, IOException {
        tileInFolder();
        loadImages(robot);
        selectOnly(robot, "b.jpg");

        findAltitudes(robot);

        assertEquals(TILE_ALTITUDE, fileNamed(robot, "b.jpg").altitude());
        assertNull(fileNamed(robot, "a.jpg").altitude());
    }

    @Test
    void findAltitudeIsDisabledWithNothingToLookUp(FxRobot robot) throws TimeoutException {
        assertTrue(robot.lookup("#findAltitudeButton").queryButton().isDisabled());
        loadImages(robot);
        selectOnly(robot, "c.jpg");
        assertTrue(robot.lookup("#findAltitudeButton").queryButton().isDisabled());

        selectOnly(robot, "a.jpg");
        assertFalse(robot.lookup("#findAltitudeButton").queryButton().isDisabled());
    }

    @Test
    void missingTilesAreDownloadedAfterConfirmation(FxRobot robot) throws TimeoutException {
        loadImages(robot);
        selectOnly(robot);

        findAltitudes(robot);

        assertEquals(List.of(List.of(TILE)), questions);
        assertEquals(List.of(URI.create("https://viewfinderpanoramas.org/dem3/L32.zip")), downloads);
        assertTrue(Files.isRegularFile(srtmFolder.resolve(TILE + ".hgt")));
        assertEquals(TILE_ALTITUDE, fileNamed(robot, "a.jpg").altitude());
        assertTrue(ors.calls().isEmpty());
    }

    @Test
    void unavailableTileIsReportedAndNotAskedAgain(FxRobot robot) throws TimeoutException {
        // final review 5b: a tile the download doesn't bring (sea tile, HTML instead of zip) - the user learns why, and
        // isn't asked for it again in this session
        downloadHasTile = false;
        loadImages(robot);
        selectOnly(robot);

        press(robot, "#findAltitudeButton");
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> robot.lookup(".dialog-pane").tryQuery().isPresent());
        final DialogPane warning = robot.lookup(".dialog-pane").queryAs(DialogPane.class);
        // ShowAlerts puts the text into a TextArea as expandable content
        final String text = ((TextArea) warning.getExpandableContent()).getText();
        assertTrue(text.contains(TILE + ": not contained in the download"), text);
        robot.interact(() -> ((Button) warning.lookupButton(ButtonType.OK)).fire());
        UiTestSupport.waitUntilIdle(controller);
        // the gap came from openrouteservice
        assertEquals(ORS_ALTITUDE, fileNamed(robot, "a.jpg").altitude());

        selectOnly(robot, "a.jpg");
        findAltitudes(robot);

        assertEquals(List.of(List.of(TILE)), questions);
        assertEquals(1, downloads.size());
    }

    @Test
    void seaTileIsRememberedBeyondTheSession(FxRobot robot) throws TimeoutException {
        // plan 11: not even the SRTM3 block has it (open sea) - remembered for 30 days like ESA's 404
        downloadHasTile = false;
        loadImages(robot);
        selectOnly(robot);

        press(robot, "#findAltitudeButton");
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> robot.lookup(".dialog-pane").tryQuery().isPresent());
        final DialogPane warning = robot.lookup(".dialog-pane").queryAs(DialogPane.class);
        robot.interact(() -> ((Button) warning.lookupButton(ButtonType.OK)).fire());
        UiTestSupport.waitUntilIdle(controller);

        assertEquals(Set.of(TILE), EsaMissingTiles.load(SrtmFormat.SRTM3, LocalDate.now()));
    }

    @Test
    void rememberedSeaTileIsNotDownloadedAgain(FxRobot robot) throws TimeoutException {
        // plan 11: a later session - no question, no download, the altitude comes from openrouteservice
        EsaMissingTiles.add(SrtmFormat.SRTM3, List.of(TILE), LocalDate.now());
        loadImages(robot);
        selectOnly(robot);

        findAltitudes(robot);

        assertTrue(questions.isEmpty(), questions.toString());
        assertTrue(downloads.isEmpty(), downloads.toString());
        assertEquals(ORS_ALTITUDE, fileNamed(robot, "a.jpg").altitude());
    }

    @Test
    void srtm3TileIsUpgradedAfterConfirmation(FxRobot robot) throws TimeoutException, IOException {
        // plan 7: SRTM3 is too coarse on steep slopes - with SRTM1 set, an SRTM3 tile is offered for an upgrade
        GeoTaggerPreferences.SRTM_DOWNLOAD_FORMAT.put(SrtmFormat.SRTM1);
        downloadSrtm1 = true;
        tileInFolder();
        loadImages(robot);
        selectOnly(robot);

        findAltitudes(robot);

        assertEquals(List.of(List.of(TILE)), upgrades);
        assertEquals(List.of(URI.create("https://step.esa.int/auxdata/dem/SRTMGL1/" + TILE + ".SRTMGL1.hgt.zip")), downloads);
        assertEquals(SRTM1_ALTITUDE, fileNamed(robot, "a.jpg").altitude());
    }

    @Test
    void failedUpgradeKeepsSrtm3AndIsNotAskedAgain(FxRobot robot) throws TimeoutException, IOException {
        GeoTaggerPreferences.SRTM_DOWNLOAD_FORMAT.put(SrtmFormat.SRTM1);
        downloadFails = true;
        tileInFolder();
        loadImages(robot);
        selectOnly(robot);

        press(robot, "#findAltitudeButton");
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> robot.lookup(".dialog-pane").tryQuery().isPresent());
        final DialogPane warning = robot.lookup(".dialog-pane").queryAs(DialogPane.class);
        final String text = ((TextArea) warning.getExpandableContent()).getText();
        assertTrue(text.contains("HTTP 503"), text);
        robot.interact(() -> ((Button) warning.lookupButton(ButtonType.OK)).fire());
        UiTestSupport.waitUntilIdle(controller);
        // the SRTM3 tile is still there and used
        assertEquals(TILE_ALTITUDE, fileNamed(robot, "a.jpg").altitude());

        selectOnly(robot, "a.jpg");
        findAltitudes(robot);

        assertEquals(1, questions.size());
    }

    @Test
    void declinedUpgradeIsNotAskedAgain(FxRobot robot) throws TimeoutException, IOException {
        // final review of plan 7: "No" to an upgrade was asked again on every run of the session
        GeoTaggerPreferences.SRTM_DOWNLOAD_FORMAT.put(SrtmFormat.SRTM1);
        answer = false;
        tileInFolder();
        loadImages(robot);
        selectOnly(robot);

        findAltitudes(robot);
        assertEquals(List.of(List.of(TILE)), upgrades);
        assertEquals(TILE_ALTITUDE, fileNamed(robot, "a.jpg").altitude());

        selectOnly(robot, "a.jpg");
        findAltitudes(robot);

        assertEquals(1, questions.size());
        assertTrue(downloads.isEmpty());
    }

    @Test
    void tileNotAtEsaIsRemembered(FxRobot robot) throws TimeoutException, IOException {
        // plan 8: ESA has no SRTM1 tile there (404) - remembered beyond the session, the user learns why
        GeoTaggerPreferences.SRTM_DOWNLOAD_FORMAT.put(SrtmFormat.SRTM1);
        notAtEsa = true;
        tileInFolder();
        loadImages(robot);
        selectOnly(robot);

        press(robot, "#findAltitudeButton");
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> robot.lookup(".dialog-pane").tryQuery().isPresent());
        final DialogPane warning = robot.lookup(".dialog-pane").queryAs(DialogPane.class);
        final String text = ((TextArea) warning.getExpandableContent()).getText();
        assertTrue(text.contains("HTTP 404"), text);
        robot.interact(() -> ((Button) warning.lookupButton(ButtonType.OK)).fire());
        UiTestSupport.waitUntilIdle(controller);

        assertEquals(Set.of(TILE), EsaMissingTiles.load(LocalDate.now()));
        assertEquals(TILE_ALTITUDE, fileNamed(robot, "a.jpg").altitude());
    }

    @Test
    void rememberedTileIsNotOfferedForUpgrade(FxRobot robot) throws TimeoutException, IOException {
        // plan 8: a later session doesn't ask again for a tile ESA doesn't have
        GeoTaggerPreferences.SRTM_DOWNLOAD_FORMAT.put(SrtmFormat.SRTM1);
        EsaMissingTiles.add(List.of(TILE), LocalDate.now());
        tileInFolder();
        loadImages(robot);
        selectOnly(robot);

        findAltitudes(robot);

        assertTrue(questions.isEmpty());
        assertTrue(downloads.isEmpty());
        assertEquals(TILE_ALTITUDE, fileNamed(robot, "a.jpg").altitude());
    }

    @Test
    void missingTileNotAtEsaComesAsSrtm3(FxRobot robot) throws TimeoutException {
        // plan 8: without the tile in the folder SRTM3 is better than nothing
        GeoTaggerPreferences.SRTM_DOWNLOAD_FORMAT.put(SrtmFormat.SRTM1);
        EsaMissingTiles.add(List.of(TILE), LocalDate.now());
        loadImages(robot);
        selectOnly(robot);

        findAltitudes(robot);

        assertEquals(List.of(List.of(TILE)), questions);
        assertEquals(List.of(URI.create("https://viewfinderpanoramas.org/dem3/L32.zip")), downloads);
        assertEquals(TILE_ALTITUDE, fileNamed(robot, "a.jpg").altitude());
    }

    @Test
    void missingTileNotAtEsaComesAsSrtm3InTheSameRun(FxRobot robot) throws TimeoutException {
        // final review of plan 8: ESA answers 404 for the first time - the SRTM3 block comes right away, not only after a
        // restart
        GeoTaggerPreferences.SRTM_DOWNLOAD_FORMAT.put(SrtmFormat.SRTM1);
        notAtEsa = true;
        loadImages(robot);
        selectOnly(robot);

        findAltitudes(robot);

        assertEquals(List.of(URI.create(ESA + TILE + ".SRTMGL1.hgt.zip"), URI.create("https://viewfinderpanoramas.org/dem3/L32.zip")),
                downloads);
        assertEquals(Set.of(TILE), EsaMissingTiles.load(LocalDate.now()));
        assertEquals(TILE_ALTITUDE, fileNamed(robot, "a.jpg").altitude());
        // the tile is there - nothing to warn about
        assertTrue(robot.lookup(".dialog-pane").tryQuery().isEmpty());
    }

    @Test
    void srtm3FormatAsksNoUpgrade(FxRobot robot) throws TimeoutException, IOException {
        tileInFolder();
        loadImages(robot);
        selectOnly(robot);

        findAltitudes(robot);

        assertTrue(questions.isEmpty());
        assertEquals(TILE_ALTITUDE, fileNamed(robot, "a.jpg").altitude());
    }

    @Test
    void declinedDownloadContinuesWithout(FxRobot robot) throws TimeoutException {
        answer = false;
        loadImages(robot);
        selectOnly(robot);

        findAltitudes(robot);

        assertEquals(List.of(List.of(TILE)), questions);
        assertTrue(downloads.isEmpty());
        assertEquals(ORS_ALTITUDE, fileNamed(robot, "a.jpg").altitude());
    }
}
