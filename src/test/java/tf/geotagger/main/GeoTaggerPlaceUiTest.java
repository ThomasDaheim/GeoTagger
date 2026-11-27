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
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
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
import tf.geo.service.NearbyPlace;
import tf.geo.service.Place;
import tf.geo.service.ReverseGeocoder;
import tf.geotagger.enrich.FakeGeocoder;
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.metadata.TestFiles;
import tf.geotagger.model.Field;
import tf.geotagger.model.MediaFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI tests of "Find place" - with a fake service, no network.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerPlaceUiTest {
    private static final Place MERAN = new Place("IT", "Italien", "Trentino-Südtirol", "Meran", null);

    private static Path exifTool;

    @TempDir
    Path dir;

    private GeoTaggerManager manager;
    private GeoTagger controller;
    private final FakeGeocoder geocoder = new FakeGeocoder(Duration.ZERO, MERAN);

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
        controller.setPlaceService(() -> geocoder);
    }

    @Stop
    void stop() {
        manager.stop();
    }

    // a.jpg with coordinates and without place, b.jpg with coordinates and place (Bozen / Altstadt), c.jpg without coordinates
    private void loadImages(FxRobot robot) throws TimeoutException {
        final Path a = TestFiles.image(dir, "a.jpg");
        final Path b = TestFiles.image(dir, "b.jpg");
        TestFiles.image(dir, "c.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.5", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", a.toString()));
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.6", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.6", "-GPS:GPSLongitudeRef#=E", "-XMP-photoshop:City=Bozen",
                    "-XMP-iptcCore:Location=Altstadt", b.toString()));
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
    }

    private static TableView<MediaFile> table(FxRobot robot) {
        return robot.lookup("#mediaTable").queryTableView();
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

    private void findPlaces(FxRobot robot) throws TimeoutException {
        UiTestSupport.fireButton(robot, "#findPlaceButton");
        UiTestSupport.waitUntilIdle(controller);
    }

    private static String status(FxRobot robot) {
        return robot.lookup("#statusLabel").queryAs(Label.class).getText();
    }

    // places around Plaça de Catalunya - the first is the best answer
    private static final List<NearbyPlace> BARCELONA = List.of(
            new NearbyPlace(new Place("ES", "Spanien", "Katalonien", "Barcelona", "Eixample"), 0.65),
            new NearbyPlace(new Place("ES", "Spanien", "Katalonien", "Barcelona", "el Raval"), 0.74),
            new NearbyPlace(new Place("ES", "Spanien", "Katalonien", "Barcelona", null), 0.94));
    // a bit further north - another grid cell, another list
    private static final List<NearbyPlace> GRACIA = List.of(
            new NearbyPlace(new Place("ES", "Spanien", "Katalonien", "Barcelona", "Gràcia"), 0.2),
            new NearbyPlace(new Place("ES", "Spanien", "Katalonien", "Barcelona", "Eixample"), 0.8));
    // another city - nothing in common with Barcelona
    private static final List<NearbyPlace> ROME = List.of(
            new NearbyPlace(new Place("IT", "Italien", "Latium", "Rom", "Trastevere"), 0.3),
            new NearbyPlace(new Place("IT", "Italien", "Latium", "Rom", "Testaccio"), 0.6));

    // runs Find place and waits for the dialog "Choose place"
    private static void findPlacesAndWaitForChoice(FxRobot robot) throws TimeoutException {
        UiTestSupport.fireButton(robot, "#findPlaceButton");
        waitForChoice(robot);
    }

    private static void waitForChoice(FxRobot robot) throws TimeoutException {
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS,
                () -> robot.lookup("#placeChoiceUse").tryQuery().map(Node::isVisible).orElse(false));
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void severalDistrictsAskForAChoice(FxRobot robot) throws TimeoutException {
        loadImages(robot);
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, BARCELONA)));
        selectOnly(robot, "a.jpg");
        findPlacesAndWaitForChoice(robot);
        final ListView<?> list = robot.lookup("#placeChoiceList").queryListView();
        assertEquals(3, list.getItems().size());

        robot.interact(() -> list.getSelectionModel().select(1));
        UiTestSupport.fireButton(robot, "#placeChoiceUse");
        UiTestSupport.waitUntilIdle(controller);

        final MediaFile a = fileNamed(robot, "a.jpg");
        assertEquals("Barcelona", a.value(Field.CITY));
        assertEquals("el Raval", a.value(Field.SUBLOCATION));
    }

    @Test
    void typedSublocationIsUsed(FxRobot robot) throws TimeoutException {
        loadImages(robot);
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, BARCELONA)));
        selectOnly(robot, "a.jpg");
        findPlacesAndWaitForChoice(robot);

        final TextField sublocation = robot.lookup("#placeChoiceSublocation").queryAs(TextField.class);
        // the text, not the typing, is tested here (plan 11b)
        robot.interact(() -> sublocation.setText("Sant Antoni"));
        UiTestSupport.fireButton(robot, "#placeChoiceUse");
        UiTestSupport.waitUntilIdle(controller);

        assertEquals("Sant Antoni", fileNamed(robot, "a.jpg").value(Field.SUBLOCATION));
    }

    @Test
    void choosingNoDistrictRemovesTheOldOne(FxRobot robot) throws TimeoutException {
        // b.jpg: Bozen / Altstadt - the user picks "Bozen" without district (final review of plan 5c)
        final List<NearbyPlace> bozen = List.of(
                new NearbyPlace(new Place("IT", "Italien", "Trentino-Südtirol", "Bozen", "Altstadt"), 0.3),
                new NearbyPlace(new Place("IT", "Italien", "Trentino-Südtirol", "Bozen", "Gries"), 0.6),
                new NearbyPlace(new Place("IT", "Italien", "Trentino-Südtirol", "Bozen", null), 0.9));
        loadImages(robot);
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, bozen)));
        selectOnly(robot, "b.jpg");
        findPlacesAndWaitForChoice(robot);

        robot.interact(() -> robot.lookup("#placeChoiceList").queryListView().getSelectionModel().select(2));
        UiTestSupport.fireButton(robot, "#placeChoiceUse");
        UiTestSupport.waitUntilIdle(controller);

        final MediaFile b = fileNamed(robot, "b.jpg");
        assertEquals("Bozen", b.value(Field.CITY));
        assertNull(b.value(Field.SUBLOCATION));
    }

    @Test
    void nearestForAllAnswersTheRestWithoutDialogs(FxRobot robot) throws TimeoutException {
        // user decision 19.11.2026: like GeoSetter's "always the nearest" - for this run, the preference stays
        loadImages(robot);
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, BARCELONA, GRACIA)));
        selectOnly(robot, "a.jpg", "b.jpg");
        findPlacesAndWaitForChoice(robot);
        final javafx.scene.control.Button nearest = robot.lookup("#placeChoiceNearestForAll").queryButton();
        assertTrue(nearest.isVisible());

        robot.interact(nearest::fire);
        UiTestSupport.waitUntilIdle(controller);

        // no second dialog - each file its best answer
        assertFalse(robot.lookup("#placeChoiceUse").tryQuery().map(Node::isVisible).orElse(false));
        final MediaFile a = fileNamed(robot, "a.jpg");
        final MediaFile b = fileNamed(robot, "b.jpg");
        assertEquals("Eixample", a.value(Field.SUBLOCATION));
        assertEquals("Gràcia", b.value(Field.SUBLOCATION));
        // one undo step for the whole run
        UiTestSupport.fireButton(robot, "#undoButton");
        assertFalse(a.hasPlace());
        assertEquals("Bozen", b.value(Field.CITY));
    }

    @Test
    void cancelKeepsTheseFiles(FxRobot robot) throws TimeoutException {
        loadImages(robot);
        // a first, b second - two cells with different places nearby, two dialogs
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, BARCELONA, GRACIA)));
        selectOnly(robot, "a.jpg", "b.jpg");
        findPlacesAndWaitForChoice(robot);
        // more to ask after this one: "Use for all" is offered
        assertTrue(robot.lookup("#placeChoiceUseForAll").tryQuery().map(Node::isVisible).orElse(false));

        UiTestSupport.fireButton(robot, "#placeChoiceCancel");
        waitForChoice(robot);
        assertFalse(robot.lookup("#placeChoiceUseForAll").tryQuery().map(Node::isVisible).orElse(false));
        UiTestSupport.fireButton(robot, "#placeChoiceUse");
        UiTestSupport.waitUntilIdle(controller);

        assertFalse(fileNamed(robot, "a.jpg").hasPlace());
        final MediaFile b = fileNamed(robot, "b.jpg");
        assertEquals("Gràcia", b.value(Field.SUBLOCATION));
        // one undo step for the whole run
        UiTestSupport.fireButton(robot, "#undoButton");
        assertEquals("Bozen", b.value(Field.CITY));
    }

    // loadImages plus d.jpg with coordinates further north - asked after a.jpg and b.jpg
    private void loadImagesWithD(FxRobot robot) throws TimeoutException {
        final Path d = TestFiles.image(dir, "d.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.7", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.7", "-GPS:GPSLongitudeRef#=E", d.toString()));
        }
        loadImages(robot);
    }

    private static void typeTestPlace(FxRobot robot) {
        robot.interact(() -> {
            robot.lookup("#placeChoiceState").queryAs(TextField.class).setText("Test");
            robot.lookup("#placeChoiceCity").queryAs(TextField.class).setText("Test");
        });
    }

    private static void assertTestPlace(FxRobot robot, String... names) {
        for (String name : names) {
            final MediaFile file = fileNamed(robot, name);
            assertEquals("Test", file.value(Field.STATE), name);
            assertEquals("Test", file.value(Field.CITY), name);
        }
    }

    @Test
    void useForAllGivesEveryFileOfTheRunTheValues(FxRobot robot) throws TimeoutException {
        // user decision 27.11.2026: "Use for all" - all files of the run get the values of the dialog: other groups
        // whatever places they have nearby, and files that needed no dialog
        loadImagesWithD(robot);
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, BARCELONA, ROME, MERAN)));
        selectOnly(robot, "a.jpg", "b.jpg", "d.jpg");
        findPlacesAndWaitForChoice(robot);

        typeTestPlace(robot);
        UiTestSupport.fireButton(robot, "#placeChoiceUseForAll");
        UiTestSupport.waitUntilIdle(controller);

        // no second dialog
        assertFalse(robot.lookup("#placeChoiceUse").tryQuery().map(Node::isVisible).orElse(false));
        assertTestPlace(robot, "a.jpg", "b.jpg", "d.jpg");
    }

    @Test
    void useForAllIsOfferedForFilesWithoutDialog(FxRobot robot) throws TimeoutException {
        // one dialog only, but b.jpg is answered without one - "Use for all" covers it
        loadImages(robot);
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, BARCELONA, MERAN)));
        selectOnly(robot, "a.jpg", "b.jpg");
        findPlacesAndWaitForChoice(robot);

        typeTestPlace(robot);
        UiTestSupport.fireButton(robot, "#placeChoiceUseForAll");
        UiTestSupport.waitUntilIdle(controller);

        assertTestPlace(robot, "a.jpg", "b.jpg");
    }

    @Test
    void useForAllKeepsEarlierAnswers(FxRobot robot) throws TimeoutException {
        loadImagesWithD(robot);
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, BARCELONA, GRACIA, MERAN)));
        selectOnly(robot, "a.jpg", "b.jpg", "d.jpg");
        findPlacesAndWaitForChoice(robot);
        robot.interact(() -> robot.lookup("#placeChoiceList").queryListView().getSelectionModel().select(1));
        UiTestSupport.fireButton(robot, "#placeChoiceUse");
        waitForChoice(robot);

        typeTestPlace(robot);
        UiTestSupport.fireButton(robot, "#placeChoiceUseForAll");
        UiTestSupport.waitUntilIdle(controller);

        assertEquals("el Raval", fileNamed(robot, "a.jpg").value(Field.SUBLOCATION));
        assertEquals("Barcelona", fileNamed(robot, "a.jpg").value(Field.CITY));
        assertTestPlace(robot, "b.jpg", "d.jpg");
    }

    @Test
    void cancelAllChangesNoFile(FxRobot robot) throws TimeoutException {
        // user decision 27.11.2026: "Cancel all" stops the whole run - no file changes, neither the ones of earlier
        // dialogs nor the ones without dialog
        loadImagesWithD(robot);
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, BARCELONA, GRACIA, MERAN)));
        selectOnly(robot, "a.jpg", "b.jpg", "d.jpg");
        findPlacesAndWaitForChoice(robot);
        UiTestSupport.fireButton(robot, "#placeChoiceUse");
        waitForChoice(robot);

        UiTestSupport.fireButton(robot, "#placeChoiceCancelAll");
        UiTestSupport.waitUntilIdle(controller);

        assertFalse(robot.lookup("#placeChoiceUse").tryQuery().map(Node::isVisible).orElse(false));
        assertFalse(fileNamed(robot, "a.jpg").hasPlace());
        assertEquals("Bozen", fileNamed(robot, "b.jpg").value(Field.CITY));
        assertFalse(fileNamed(robot, "d.jpg").hasPlace());
        assertTrue(robot.lookup("#undoButton").queryButton().isDisabled());
        assertEquals("Find place cancelled - no file changed", status(robot));
    }

    @Test
    void radiusZeroNeverAsks(FxRobot robot) throws TimeoutException {
        GeoTaggerPreferences.PLACE_CHOICE_RADIUS_KM.put(0.0);
        loadImages(robot);
        robot.interact(() -> controller.setPlaceService(() -> new FakeGeocoder(Duration.ZERO, BARCELONA)));
        selectOnly(robot, "a.jpg");

        findPlaces(robot);

        assertFalse(robot.lookup("#placeChoiceUse").tryQuery().isPresent());
        assertEquals("Eixample", fileNamed(robot, "a.jpg").value(Field.SUBLOCATION));
    }

    @Test
    void findPlaceIsDisabledWithoutFolder(FxRobot robot) {
        assertTrue(robot.lookup("#findPlaceButton").queryButton().isDisabled());
    }

    @Test
    void findPlaceFillsListedFilesWithoutPlace(FxRobot robot) throws TimeoutException {
        loadImages(robot);
        selectOnly(robot);

        findPlaces(robot);

        final MediaFile a = fileNamed(robot, "a.jpg");
        assertEquals("IT", a.value(Field.COUNTRY_CODE));
        assertEquals("Italien", a.value(Field.COUNTRY));
        assertEquals("Trentino-Südtirol", a.value(Field.STATE));
        assertEquals("Meran", a.value(Field.CITY));
        assertNull(a.value(Field.SUBLOCATION));
        assertEquals("Bozen", fileNamed(robot, "b.jpg").value(Field.CITY));
        assertFalse(fileNamed(robot, "c.jpg").isChanged());
        assertEquals(1, geocoder.requests().size());
        assertEquals("Places found for 1 file", status(robot));

        // one undo step for the whole run
        UiTestSupport.fireButton(robot, "#undoButton");
        assertFalse(a.hasPlace());
        assertTrue(robot.lookup("#undoButton").queryButton().isDisabled());
    }

    @Test
    void automaticSelectionAfterLoadingDoesNotCount(FxRobot robot) throws TimeoutException {
        // user decision 15.11.2026: the first file selected by GeoTagger after loading is no selection for "Find place"
        final Path a = TestFiles.image(dir, "a.jpg");
        final Path b = TestFiles.image(dir, "b.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.6", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.6", "-GPS:GPSLongitudeRef#=E", "-XMP-photoshop:City=Bozen", a.toString()));
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.5", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", b.toString()));
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
        assertEquals(List.of(fileNamed(robot, "a.jpg")), List.copyOf(table(robot).getSelectionModel().getSelectedItems()));

        findPlaces(robot);

        assertEquals("Bozen", fileNamed(robot, "a.jpg").value(Field.CITY));
        assertEquals("Meran", fileNamed(robot, "b.jpg").value(Field.CITY));
    }

    @Test
    void findPlaceOverwritesSelectedFiles(FxRobot robot) throws TimeoutException {
        loadImages(robot);
        selectOnly(robot, "b.jpg");

        findPlaces(robot);

        final MediaFile b = fileNamed(robot, "b.jpg");
        assertEquals("Meran", b.value(Field.CITY));
        assertEquals("Italien", b.value(Field.COUNTRY));
        // the old sublocation doesn't belong to the new place
        assertNull(b.value(Field.SUBLOCATION));
        assertFalse(fileNamed(robot, "a.jpg").hasPlace());
    }

    @Test
    void mapEditsWaitWhileFindingPlaces(FxRobot robot) throws TimeoutException {
        // the place found for the old position must not land on a file moved meanwhile (final review of plan 5)
        final CountDownLatch release = new CountDownLatch(1);
        final ReverseGeocoder blocking = new ReverseGeocoder() {
            @Override
            public Optional<Place> reverse(LatLon position) {
                try {
                    release.await(20, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                return Optional.of(MERAN);
            }

            @Override
            public Duration minRequestInterval() {
                return Duration.ZERO;
            }

            @Override
            public String name() {
                return "Blocking";
            }
        };
        loadImages(robot);
        UiTestSupport.waitUntilMapReady(controller);
        selectOnly(robot);
        robot.interact(() -> controller.setPlaceService(() -> blocking));
        UiTestSupport.fireButton(robot, "#findPlaceButton");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, controller::isBusy);

        final String marker = "geoMarkers['" + dir.resolve("a.jpg").toString().replace("\\", "\\\\") + "']";
        js(marker + ".setLatLng([41.9, 12.5]); " + marker + ".fire('dragend')");
        WaitForAsyncUtils.waitForFxEvents();

        final MediaFile a = fileNamed(robot, "a.jpg");
        assertEquals(46.5, a.latitude(), 1e-9);
        // the marker is back at the position of the file
        assertEquals(46.5, ((Number) js(marker + ".getLatLng().lat")).doubleValue(), 1e-9);

        release.countDown();
        UiTestSupport.waitUntilIdle(controller);
        assertEquals("Meran", a.value(Field.CITY));
    }

    // runs the script on the JavaFX thread and returns its result
    private Object js(String script) {
        return WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(
                () -> controller.mapPane().mapView().getWebView().getEngine().executeScript(script)));
    }

    @Test
    void findPlaceIsDisabledWithNothingToLookUp(FxRobot robot) throws TimeoutException {
        // user feedback 16.11.2026: a file without coordinates selected - the button shouldn't be usable
        loadImages(robot);
        selectOnly(robot, "c.jpg");
        assertTrue(robot.lookup("#findPlaceButton").queryButton().isDisabled());

        selectOnly(robot, "a.jpg");
        assertFalse(robot.lookup("#findPlaceButton").queryButton().isDisabled());
        assertTrue(geocoder.requests().isEmpty());
    }
}
