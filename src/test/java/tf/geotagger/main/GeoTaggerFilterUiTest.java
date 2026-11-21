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
import java.util.List;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Button;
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
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.metadata.TestFiles;
import tf.geotagger.model.FileFilter;
import tf.geotagger.model.FilterGroup;
import tf.geotagger.model.MediaFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI tests of the combinable filters - see plan 7.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerFilterUiTest {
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

    // a.jpg with coordinates and without place, b.jpg with coordinates and place, c.jpg without coordinates
    private void loadImages(FxRobot robot) throws TimeoutException {
        final Path a = TestFiles.image(dir, "a.jpg");
        final Path b = TestFiles.image(dir, "b.jpg");
        TestFiles.image(dir, "c.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.5", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", a.toString()));
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.6", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.6", "-GPS:GPSLongitudeRef#=E", "-XMP-photoshop:City=Bozen", b.toString()));
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
    }

    private static TableView<MediaFile> table(FxRobot robot) {
        return robot.lookup("#mediaTable").queryTableView();
    }

    private static List<String> listed(FxRobot robot) {
        return table(robot).getItems().stream().map(file -> file.path().getFileName().toString()).sorted().toList();
    }

    private static String result(FxRobot robot) {
        return robot.lookup("#filterResult").queryAs(javafx.scene.control.Label.class).getText();
    }

    private static Button button(FxRobot robot, String id) {
        return robot.lookup(id).queryButton();
    }

    // without the mouse - see GeoTaggerAltitudeUiTest.press
    private static void press(FxRobot robot, String id) {
        final Button button = button(robot, id);
        robot.interact(button::fire);
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void clickingSwitchesThroughTheValues(FxRobot robot) throws TimeoutException {
        loadImages(robot);
        assertEquals("Coordinates", button(robot, "#filter-coordinates").getText());
        assertEquals(3, listed(robot).size());

        assertEquals("3 files", result(robot));

        press(robot, "#filter-coordinates");
        assertEquals("Without coordinates", button(robot, "#filter-coordinates").getText());
        assertEquals("1 of 3 files", result(robot));
        assertEquals(List.of("c.jpg"), listed(robot));
        assertTrue(button(robot, "#filter-coordinates").getStyleClass().contains("filter-active"));

        press(robot, "#filter-coordinates");
        assertEquals("With coordinates", button(robot, "#filter-coordinates").getText());
        assertEquals("2 of 3 files", result(robot));
        assertEquals(List.of("a.jpg", "b.jpg"), listed(robot));

        press(robot, "#filter-coordinates");
        assertEquals("Coordinates", button(robot, "#filter-coordinates").getText());
        assertEquals(3, listed(robot).size());
        assertEquals("3 files", result(robot));
        assertFalse(button(robot, "#filter-coordinates").getStyleClass().contains("filter-active"));
    }

    @Test
    void filterClickKeepsTheSelection(FxRobot robot) throws TimeoutException {
        // final review of plan 7: a click on a filter cleared the selection, also of files still listed
        loadImages(robot);
        final TableView<MediaFile> table = table(robot);
        final MediaFile a = table.getItems().stream().filter(file -> file.path().getFileName().toString().equals("a.jpg")).findFirst()
                .orElseThrow();
        robot.interact(() -> table.getSelectionModel().clearAndSelect(table.getItems().indexOf(a)));

        // "without place", then "images": a stays listed both times
        press(robot, "#filter-place");
        press(robot, "#filter-kind");
        assertEquals(List.of("a.jpg", "c.jpg"), listed(robot));

        assertEquals(List.of(a), List.copyOf(table.getSelectionModel().getSelectedItems()));
    }

    @Test
    void groupsCombine(FxRobot robot) throws TimeoutException {
        loadImages(robot);

        press(robot, "#filter-coordinates");
        press(robot, "#filter-coordinates");
        press(robot, "#filter-place");

        // exactly the files "Find place" would look up - one number for the result, not one per button
        assertEquals(List.of("a.jpg"), listed(robot));
        assertEquals("1 of 3 files", result(robot));
    }

    @Test
    void emptyCombinationDisablesActions(FxRobot robot) throws TimeoutException {
        loadImages(robot);

        // without coordinates and with place: none
        press(robot, "#filter-coordinates");
        press(robot, "#filter-place");
        press(robot, "#filter-place");

        assertTrue(listed(robot).isEmpty());
        assertTrue(button(robot, "#findPlaceButton").isDisabled());
        assertTrue(button(robot, "#findAltitudeButton").isDisabled());
        assertTrue(button(robot, "#editButton").isDisabled());
        assertEquals("With place", button(robot, "#filter-place").getText());
        assertEquals("0 of 3 files", result(robot));

        press(robot, "#filterReset");
        assertEquals(3, listed(robot).size());
        assertEquals("Place", button(robot, "#filter-place").getText());
    }

    @Test
    void clickStoresTheFilter(FxRobot robot) throws TimeoutException {
        // restored at the next start - see GeoTaggerFilterRestoreUiTest (a second start in the same TestFX window
        // breaks JMetro's skins)
        loadImages(robot);
        press(robot, "#filter-coordinates");
        press(robot, "#filter-kind");

        assertEquals(FilterGroup.KIND.next(FilterGroup.COORDINATES.next(FileFilter.all())), FilterSettings.load());
    }
}
