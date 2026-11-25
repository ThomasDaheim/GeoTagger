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
import javafx.scene.Node;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SplitMenuButton;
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
import org.testfx.matcher.control.LabeledMatchers;
import org.testfx.util.WaitForAsyncUtils;
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.metadata.TestFiles;
import tf.geotagger.track.GpxTrack;
import tf.geotagger.track.TrackPoints;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI tests of the track list: GPX files of the folder, showing them on the map, unreadable files.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerTrackUiTest {
    private static final String TOUR = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><extensions><line xmlns="http://www.topografix.com/GPX/gpx_style/0/2"><color>0000FF</color></line></extensions><trkseg>
                <trkpt lat="46.50" lon="11.50"><time>2026-11-04T10:00:00Z</time></trkpt>
                <trkpt lat="46.51" lon="11.51"><time>2026-11-04T10:01:00Z</time></trkpt>
                <trkpt lat="46.52" lon="11.52"><time>2026-11-04T10:02:00Z</time></trkpt>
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
        // without ExifTool GeoTagger would show a modal "ExifTool not found" - skip instead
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

    // a.jpg, tour.gpx with three points, broken.gpx that isn't XML
    private void loadFolder(FxRobot robot) throws IOException, TimeoutException {
        TestFiles.image(dir, "a.jpg");
        Files.writeString(dir.resolve("tour.gpx"), TOUR, StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("broken.gpx"), "no xml", StandardCharsets.UTF_8);
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
        UiTestSupport.waitUntilMapReady(controller);
    }

    private Object js(String script) {
        return WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(
                () -> controller.mapPane().mapView().getWebView().getEngine().executeScript(script)));
    }

    private static int number(Object value) {
        return ((Number) value).intValue();
    }

    private static ListView<GpxTrack> trackList(FxRobot robot) {
        return robot.lookup("#trackList").queryListView();
    }

    private static GpxTrack track(FxRobot robot, String name) {
        return trackList(robot).getItems().stream()
                .filter(track -> track.file().getFileName().toString().equals(name))
                .findFirst().orElseThrow();
    }

    private static SplitMenuButton addGpxButton(FxRobot robot) {
        return robot.lookup("#addGpxButton").queryAs(SplitMenuButton.class);
    }

    // the drop down as it is shown when it opens
    private static List<MenuItem> recentGpxItems(FxRobot robot) {
        final TrackListPane tracks = robot.lookup("#trackListPane").queryAs(TrackListPane.class);
        robot.interact(tracks::updateRecentGpxFiles);
        return List.copyOf(addGpxButton(robot).getItems());
    }

    private Path gpxFile(String name) throws IOException {
        return Files.writeString(Files.createDirectories(dir.resolve("elsewhere")).resolve(name), TOUR, StandardCharsets.UTF_8);
    }

    @Test
    void addedGpxFileIsRemembered(FxRobot robot) throws IOException {
        // plan 12: "+ GPX" lists the recently added GPX files like "Open folder..." the folders
        final Path added = gpxFile("added.gpx");
        final TrackListPane tracks = robot.lookup("#trackListPane").queryAs(TrackListPane.class);

        robot.interact(() -> tracks.addGpxFiles(List.of(added)));

        assertTrue(recentGpxItems(robot).stream().anyMatch(item -> added.toString().equals(item.getText())));
        // final review of plan 12: the split button had lost its text
        assertEquals("+ GPX", addGpxButton(robot).getText());
    }

    @Test
    void recentGpxFromTheDropDown(FxRobot robot) throws IOException {
        final Path recent = gpxFile("recent.gpx");
        robot.interact(() -> GeoTaggerPreferences.getRecentGpxFiles().addRecentFile(recent.toString()));
        final MenuItem item = recentGpxItems(robot).stream().filter(candidate -> recent.toString().equals(candidate.getText()))
                .findFirst().orElseThrow();

        robot.interact(item::fire);

        assertTrue(track(robot, "recent.gpx").shownProperty().get());
    }

    @Test
    void deletedRecentGpxIsDropped(FxRobot robot) throws IOException {
        final Path deleted = gpxFile("deleted.gpx");
        robot.interact(() -> GeoTaggerPreferences.getRecentGpxFiles().addRecentFile(deleted.toString()));
        Files.delete(deleted);

        final List<MenuItem> items = recentGpxItems(robot);

        assertTrue(items.stream().noneMatch(item -> deleted.toString().equals(item.getText())), items.toString());
        final Path other = gpxFile("other.gpx");
        final TrackListPane tracks = robot.lookup("#trackListPane").queryAs(TrackListPane.class);
        robot.interact(() -> tracks.addGpxFiles(List.of(other)));
        assertTrue(track(robot, "other.gpx").shownProperty().get());
    }

    @Test
    void gpxFilesOfTheFolderAreListed(FxRobot robot) throws IOException, TimeoutException {
        loadFolder(robot);
        assertEquals(List.of("broken.gpx", "tour.gpx"), trackList(robot).getItems().stream()
                .map(track -> track.file().getFileName().toString()).sorted().toList());
        assertTrue(trackList(robot).getItems().stream().noneMatch(track -> track.shownProperty().get()));
    }

    @Test
    void addedGpxFilesStayWhenAFolderIsOpened(FxRobot robot) throws IOException, TimeoutException {
        // user feedback 16.11.2026: a GPX file added with "+ GPX" was closed by opening a folder
        final Path extra = Files.writeString(Files.createDirectory(dir.resolve("elsewhere")).resolve("extra.gpx"), TOUR,
                StandardCharsets.UTF_8);
        final TrackListPane tracks = robot.lookup("#trackListPane").queryAs(TrackListPane.class);
        robot.interact(() -> tracks.addTracks(List.of(extra)));

        loadFolder(robot);

        assertEquals(List.of("broken.gpx", "extra.gpx", "tour.gpx"), trackList(robot).getItems().stream()
                .map(track -> track.file().getFileName().toString()).sorted().toList());
        assertTrue(track(robot, "extra.gpx").shownProperty().get());
    }

    @Test
    void checkingATrackShowsItOnTheMap(FxRobot robot) throws IOException, TimeoutException {
        loadFolder(robot);
        final GpxTrack tour = track(robot, "tour.gpx");
        robot.interact(() -> tour.shownProperty().set(true));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> tour.state() == GpxTrack.State.LOADED);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(1, number(js("geoVisibleTrackCount()")));

        robot.interact(() -> tour.shownProperty().set(false));
        assertEquals(0, number(js("geoVisibleTrackCount()")));
        assertEquals(1, number(js("geoTrackCount()")));
    }

    @Test
    void trackColourComesFromTheFile(FxRobot robot) throws IOException, TimeoutException {
        loadFolder(robot);
        final GpxTrack tour = track(robot, "tour.gpx");
        robot.interact(() -> tour.shownProperty().set(true));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> tour.state() == GpxTrack.State.LOADED);
        WaitForAsyncUtils.waitForFxEvents();
        final String id = "'" + tour.id().replace("\\", "\\\\") + "'";
        assertEquals("#0000FF", js("geoTracks[" + id + "].getLayers()[0].options.color"));
    }

    // checks tour.gpx, waits until it is loaded and selects it in the list
    private GpxTrack selectLoadedTour(FxRobot robot) throws TimeoutException {
        final GpxTrack tour = track(robot, "tour.gpx");
        robot.interact(() -> tour.shownProperty().set(true));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> tour.state() == GpxTrack.State.LOADED);
        robot.interact(() -> trackList(robot).getSelectionModel().select(tour));
        WaitForAsyncUtils.waitForFxEvents();
        return tour;
    }

    @Test
    void selectedTracksShowTheirPoints(FxRobot robot) throws IOException, TimeoutException {
        loadFolder(robot);
        selectLoadedTour(robot);

        final TableView<TrackPoints.Row> points = robot.lookup("#trackPoints").queryTableView();
        assertEquals(3, points.getItems().size());
        assertTrue(robot.lookup(".label").match(LabeledMatchers.hasText("3 points")).tryQuery().isPresent());
    }

    @Test
    void selectingATrackLoadsItsPoints(FxRobot robot) throws IOException, TimeoutException {
        loadFolder(robot);
        final GpxTrack tour = track(robot, "tour.gpx");

        // not checked - only selected
        robot.interact(() -> trackList(robot).getSelectionModel().select(tour));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> tour.state() == GpxTrack.State.LOADED);
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(3, robot.lookup("#trackPoints").queryTableView().getItems().size());
        // loaded for the points, but not shown on the map
        assertFalse(tour.shownProperty().get());
        assertEquals(0, number(js("geoVisibleTrackCount()")));
    }

    @Test
    void checkingATrackSelectsIt(FxRobot robot) throws IOException, TimeoutException {
        loadFolder(robot);
        final GpxTrack tour = track(robot, "tour.gpx");
        final Node check = robot.lookup("#trackList .list-cell").queryAllAs(ListCell.class).stream()
                .filter(cell -> cell.getItem() == tour).findFirst().orElseThrow().getGraphic();

        robot.clickOn(check);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> tour.state() == GpxTrack.State.LOADED);
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(tour.shownProperty().get());
        assertEquals(List.of(tour), List.copyOf(trackList(robot).getSelectionModel().getSelectedItems()));
        assertEquals(3, robot.lookup("#trackPoints").queryTableView().getItems().size());
    }

    @Test
    void selectingAPointCentersTheMap(FxRobot robot) throws IOException, TimeoutException {
        loadFolder(robot);
        selectLoadedTour(robot);
        final TableView<TrackPoints.Row> points = robot.lookup("#trackPoints").queryTableView();

        robot.interact(() -> points.getSelectionModel().select(2));
        WaitForAsyncUtils.waitForFxEvents();

        // in pixels: Leaflet keeps the map on whole pixels - at a low zoom getCenter() is up to half a pixel (~0.01°) off
        final String point = "myMap.latLngToContainerPoint([46.52, 11.52])";
        assertEquals(((Number) js("myMap.getSize().x / 2")).doubleValue(), ((Number) js(point + ".x")).doubleValue(), 1.0);
        assertEquals(((Number) js("myMap.getSize().y / 2")).doubleValue(), ((Number) js(point + ".y")).doubleValue(), 1.0);
    }

    @Test
    void selectedPointGetsAMarker(FxRobot robot) throws IOException, TimeoutException {
        // plan 12: a circle at the selected point of the list, gone without a selection
        loadFolder(robot);
        selectLoadedTour(robot);
        final TableView<TrackPoints.Row> points = robot.lookup("#trackPoints").queryTableView();

        robot.interact(() -> points.getSelectionModel().select(2));
        WaitForAsyncUtils.waitForFxEvents();
        final String[] shown = String.valueOf(js("geoPositionShown()")).split(",");
        assertEquals(46.52, Double.parseDouble(shown[0]), 1e-6);
        assertEquals(11.52, Double.parseDouble(shown[1]), 1e-6);

        robot.interact(() -> points.getSelectionModel().clearSelection());
        WaitForAsyncUtils.waitForFxEvents();
        assertNull(js("geoPositionShown()"));

        robot.interact(() -> points.getSelectionModel().select(1));
        robot.interact(() -> trackList(robot).getSelectionModel().clearSelection());
        WaitForAsyncUtils.waitForFxEvents();
        assertNull(js("geoPositionShown()"));
    }

    @Test
    void updatingThePointsKeepsTheMap(FxRobot robot) throws IOException, TimeoutException {
        loadFolder(robot);
        final GpxTrack tour = selectLoadedTour(robot);
        final TableView<TrackPoints.Row> points = robot.lookup("#trackPoints").queryTableView();
        robot.interact(() -> points.getSelectionModel().select(2));
        js("myMap.setView([40.0, 5.0], 8, {animate: false})");

        // the selection of the tracks changes - the list of points is filled again
        robot.interact(() -> trackList(robot).getSelectionModel().clearAndSelect(trackList(robot).getItems().indexOf(tour)));
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(40.0, ((Number) js("myMap.getCenter().lat")).doubleValue(), 0.1);
    }

    @Test
    void unreadableGpxIsMarked(FxRobot robot) throws IOException, TimeoutException {
        loadFolder(robot);
        final GpxTrack broken = track(robot, "broken.gpx");
        robot.interact(() -> broken.shownProperty().set(true));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> broken.state() == GpxTrack.State.FAILED);
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(broken.shownProperty().get());
        assertEquals(0, number(js("geoTrackCount()")));
        assertTrue(robot.lookup(".list-cell").match(LabeledMatchers.hasText("broken.gpx (unreadable)")).tryQuery().isPresent());
    }
}