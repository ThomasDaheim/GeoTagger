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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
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
import tf.geo.LatLon;
import tf.geo.map.MapPopup;
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.metadata.TestFiles;
import tf.geotagger.model.MediaFile;
import tf.geotagger.track.GpxTrack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI tests of "Include subfolders" without reading the folder again (plan 12): on - only the new files are read, off -
 * the files of the subfolders leave the list.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerSubfoldersUiTest {
    private static final String GPX = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><name>t</name><trkseg>
                <trkpt lat="46.5" lon="11.5"><time>2026-09-02T09:00:00Z</time></trkpt>
                <trkpt lat="46.51" lon="11.51"><time>2026-09-02T09:01:00Z</time></trkpt>
              </trkseg></trk>
            </gpx>
            """;

    private static Path exifTool;

    @TempDir
    Path dir;

    private GeoTaggerManager manager;
    private GeoTagger controller;

    @BeforeAll
    static void requireExifTool() {
        exifTool = ExifToolTestSupport.require();
    }

    @Start
    void start(Stage stage) throws IOException {
        UiTestSupport.preparePreferences(exifTool);
        manager = UiTestSupport.start(stage);
        controller = manager.controller();
    }

    @Stop
    void stop() {
        manager.stop();
    }

    // a.jpg at 46.5 / 11.5 in the folder, sub/b.jpg at 46.6 / 11.6 and sub/t.gpx in a subfolder
    private void createFolder() throws IOException {
        final Path a = TestFiles.image(dir, "a.jpg");
        final Path sub = Files.createDirectories(dir.resolve("sub"));
        final Path b = TestFiles.image(sub, "b.jpg");
        Files.writeString(sub.resolve("t.gpx"), GPX, StandardCharsets.UTF_8);
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.5", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", a.toString()));
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.6", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.6", "-GPS:GPSLongitudeRef#=E", b.toString()));
        }
    }

    // loads the folder with the check box set as given - like the user, the check box shows what was loaded
    private void load(FxRobot robot, boolean includeSubfolders) throws TimeoutException {
        robot.interact(() -> {
            check(robot).setSelected(includeSubfolders);
            controller.loadFolder(dir, includeSubfolders);
        });
        UiTestSupport.waitUntilIdle(controller);
    }

    private static CheckBox check(FxRobot robot) {
        return robot.lookup("#includeSubfoldersCheck").queryAs(CheckBox.class);
    }

    private void toggleSubfolders(FxRobot robot) throws TimeoutException {
        UiTestSupport.fireButton(robot, "#includeSubfoldersCheck");
        UiTestSupport.waitUntilIdle(controller);
    }

    private static TableView<MediaFile> table(FxRobot robot) {
        return robot.lookup("#mediaTable").queryTableView();
    }

    private static MediaFile fileNamed(FxRobot robot, String name) {
        return table(robot).getItems().stream().filter(file -> file.path().getFileName().toString().equals(name))
                .findFirst().orElseThrow(() -> new AssertionError("No " + name));
    }

    private static List<String> names(FxRobot robot) {
        return table(robot).getItems().stream().map(file -> file.path().getFileName().toString()).sorted().toList();
    }

    private static List<String> trackNames(FxRobot robot) {
        final ListView<GpxTrack> tracks = robot.lookup("#trackList").queryListView();
        return tracks.getItems().stream().map(track -> track.file().getFileName().toString()).sorted().toList();
    }

    private void change(FxRobot robot, String name) {
        final MediaFile file = fileNamed(robot, name);
        robot.interact(() -> controller.setPosition(List.of(file), new LatLon(45.0, 9.0), "Test"));
    }

    private static String status(FxRobot robot) {
        return robot.lookup("#statusLabel").queryAs(Label.class).getText();
    }

    @Test
    void includingReadsOnlyNewFiles(FxRobot robot) throws IOException, TimeoutException {
        createFolder();
        load(robot, false);
        change(robot, "a.jpg");
        final MediaFile a = fileNamed(robot, "a.jpg");

        toggleSubfolders(robot);

        assertEquals(List.of("a.jpg", "b.jpg"), names(robot));
        // not read again: the same object with its change
        assertSame(a, fileNamed(robot, "a.jpg"));
        assertTrue(a.isChanged());
        assertEquals(List.of("t.gpx"), trackNames(robot));
    }

    @Test
    void includingWithoutNewFilesReadsNothing(FxRobot robot) throws IOException, TimeoutException {
        TestFiles.image(dir, "a.jpg");
        load(robot, false);
        final MediaFile a = fileNamed(robot, "a.jpg");

        toggleSubfolders(robot);

        assertEquals("No further files in the subfolders", status(robot));
        assertSame(a, fileNamed(robot, "a.jpg"));
    }

    @Test
    void excludingRemovesWithoutReading(FxRobot robot) throws IOException, TimeoutException {
        createFolder();
        load(robot, true);
        change(robot, "a.jpg");
        final MediaFile a = fileNamed(robot, "a.jpg");

        toggleSubfolders(robot);

        assertEquals(List.of("a.jpg"), names(robot));
        assertSame(a, fileNamed(robot, "a.jpg"));
        assertTrue(a.isChanged());
        assertEquals(List.of(), trackNames(robot));
        assertFalse(check(robot).isSelected());
    }

    @Test
    void excludingWithoutSubfolderFilesKeepsUndo(FxRobot robot) throws IOException, TimeoutException {
        // final review of plan 12: nothing leaves the list - the undo steps of the folder's files stay
        TestFiles.image(dir, "a.jpg");
        load(robot, true);
        change(robot, "a.jpg");
        assertFalse(robot.lookup("#undoButton").queryButton().isDisabled());

        toggleSubfolders(robot);

        assertFalse(check(robot).isSelected());
        assertFalse(robot.lookup("#undoButton").queryButton().isDisabled());
    }

    @Test
    void excludingAsksForChangesInSubfolders(FxRobot robot) throws IOException, TimeoutException {
        createFolder();
        load(robot, true);
        change(robot, "b.jpg");

        // the question is modal - firing mustn't wait for it to close
        WaitForAsyncUtils.asyncFx(check(robot)::fire);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> robot.lookup(".dialog-pane").tryQuery().isPresent());
        final DialogPane question = robot.lookup(".dialog-pane").queryAs(DialogPane.class);
        robot.interact(() -> ((Button) question.lookupButton(ButtonType.CANCEL)).fire());
        UiTestSupport.waitUntilIdle(controller);

        assertTrue(check(robot).isSelected());
        assertEquals(List.of("a.jpg", "b.jpg"), names(robot));
        assertTrue(fileNamed(robot, "b.jpg").isChanged());
    }

    @Test
    void topFolderChangesSurviveBothWays(FxRobot robot) throws IOException, TimeoutException {
        createFolder();
        load(robot, false);
        change(robot, "a.jpg");
        final MediaFile a = fileNamed(robot, "a.jpg");

        toggleSubfolders(robot);
        toggleSubfolders(robot);

        assertEquals(List.of("a.jpg"), names(robot));
        assertSame(a, fileNamed(robot, "a.jpg"));
        assertTrue(a.isChanged());
    }

    @Test
    void removedFilesLeaveSelectionAndPopup(FxRobot robot) throws IOException, TimeoutException {
        createFolder();
        load(robot, true);
        UiTestSupport.waitUntilMapReady(controller);
        final MediaFile b = fileNamed(robot, "b.jpg");
        robot.interact(() -> table(robot).getSelectionModel().clearAndSelect(table(robot).getItems().indexOf(b)));
        robot.interact(() -> controller.mapPane().showPopup(b, new MapPopup("b.jpg", List.of(), List.of())));
        WaitForAsyncUtils.waitForFxEvents();

        toggleSubfolders(robot);

        assertFalse(table(robot).getSelectionModel().getSelectedItems().contains(b));
        // the popup is closed or follows the selection to another file - it doesn't show the removed one
        final Object popup = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> controller.mapPane().mapView()
                .getWebView().getEngine().executeScript("geoPopupOpen() ? geoPopup.getContent().textContent : ''")));
        assertFalse(String.valueOf(popup).contains("b.jpg"), String.valueOf(popup));
    }

    @Test
    void newFilesRespectTheFilter(FxRobot robot) throws IOException, TimeoutException {
        // a.jpg has coordinates, sub/c.jpg none - filter "Without coordinates"
        TestFiles.image(dir, "a.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.5", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", dir.resolve("a.jpg").toString()));
        }
        TestFiles.image(Files.createDirectories(dir.resolve("sub")), "c.jpg");
        load(robot, false);
        UiTestSupport.fireButton(robot, "#filter-coordinates");
        assertEquals("Without coordinates", robot.lookup("#filter-coordinates").queryButton().getText());

        toggleSubfolders(robot);

        assertEquals(List.of("c.jpg"), names(robot));
        assertEquals("1 of 2 files", robot.lookup("#filterResult").queryAs(Label.class).getText());
    }
}
