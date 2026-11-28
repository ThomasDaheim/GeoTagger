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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.image.ImageView;
import javafx.scene.text.Text;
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
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.metadata.TestFiles;
import tf.geotagger.model.MediaFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI tests of the main window: start, loading a folder, filters.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerUiTest {
    private static Path exifTool;

    @TempDir
    Path dir;

    private Stage stage;
    private GeoTaggerManager manager;
    private GeoTagger controller;

    @BeforeAll
    static void requireExifTool() {
        // without ExifTool GeoTagger would show a modal "ExifTool not found" - skip instead
        exifTool = ExifToolTestSupport.require();
    }

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        UiTestSupport.preparePreferences(exifTool);
        // column widths saved by plan 4 / 4b under the old key - the columns have changed since (see oldColumnSettingsAreIgnored)
        for (int column = 0; column < 6; column++) {
            GeoTaggerPreferences.store().put("mediaTable-ColumnWidth-" + column, "45");
        }
        manager = UiTestSupport.start(stage);
        controller = manager.controller();
    }

    @Stop
    void stop() {
        manager.stop();
    }

    // a.jpg with GPS and city, b.jpg and c.png without
    private void loadThreeImages(FxRobot robot) throws TimeoutException {
        final Path withGps = TestFiles.image(dir, "a.jpg");
        TestFiles.image(dir, "b.jpg");
        TestFiles.image(dir, "c.png");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.5", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", "-XMP-photoshop:City=Meran", withGps.toString()));
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
    }

    @Test
    void windowsHaveTheIcon(FxRobot robot) throws TimeoutException {
        // plan 13: the GeoTagger icon in all sizes - main window and own dialogs
        assertEquals(AppInfo.icons().size(), stage.getIcons().size());
        loadThreeImages(robot);
        robot.interact(() -> robot.lookup("#mediaTable").queryTableView().getSelectionModel().select(0));

        UiTestSupport.openEditDialogWithButton(robot);

        final Stage edit = (Stage) robot.lookup("#editOk").query().getScene().getWindow();
        try {
            assertEquals(AppInfo.icons().size(), edit.getIcons().size());
        } finally {
            robot.interact(edit::close);
        }
    }

    @Test
    void dragAndDropStartsOnlyOnAFile(FxRobot robot) throws TimeoutException {
        // a drag in the header resizes or moves columns (user feedback: resizing moved the column instead) - checked
        // without a real drag: the robot sometimes hangs for minutes in the drag & drop loop of Windows
        loadThreeImages(robot);
        final Node header = robot.lookup("#mediaTable .column-header").match(node -> "nameColumn".equals(node.getId())).query();
        final Node headerLabel = robot.from(header).lookup(".label").query();
        final Node cell = robot.lookup("#mediaTable .table-row-cell .table-cell").query();

        assertFalse(controller.startsOnARow(header));
        assertFalse(controller.startsOnARow(headerLabel));
        assertTrue(controller.startsOnARow(cell));
    }

    @SuppressWarnings("unchecked")
    private static Comparator<Object> comparator(FxRobot robot, String columnId) {
        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
        return (Comparator<Object>) table.getColumns().stream().filter(column -> columnId.equals(column.getId()))
                .findFirst().orElseThrow().getComparator();
    }

    @Test
    void valueColumnsSortByTheirValue(FxRobot robot) {
        final Comparator<Object> altitude = comparator(robot, "altitudeColumn");
        assertTrue(altitude.compare("250 m", "1000 m") < 0);
        assertTrue(altitude.compare("-5 m", "250 m") < 0);
        assertTrue(altitude.compare("", "-5 m") < 0);
        final Comparator<Object> coordinates = comparator(robot, "coordinatesColumn");
        assertTrue(coordinates.compare("S10°0'0.00\"; E1°0'0.00\"", "N5°0'0.00\"; E1°0'0.00\"") < 0);
        assertTrue(coordinates.compare("N5°0'0.00\"; W1°0'0.00\"", "N5°0'0.00\"; E1°0'0.00\"") < 0);
        assertTrue(coordinates.compare("", "S10°0'0.00\"; E1°0'0.00\"") < 0);
    }

    @Test
    void includeSubfoldersReloadsTheFolder(FxRobot robot) throws IOException, TimeoutException {
        // user feedback 16.11.2026: switching the check box should update the open folder
        TestFiles.image(dir, "a.jpg");
        TestFiles.image(Files.createDirectory(dir.resolve("sub")), "b.jpg");
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
        assertEquals(1, table.getItems().size());

        UiTestSupport.fireButton(robot, "#includeSubfoldersCheck");
        UiTestSupport.waitUntilIdle(controller);
        assertEquals(2, table.getItems().size());

        UiTestSupport.fireButton(robot, "#includeSubfoldersCheck");
        UiTestSupport.waitUntilIdle(controller);
        assertEquals(1, table.getItems().size());
    }

    @Test
    void subfolderCheckGoesBackWhenSavingFails(FxRobot robot) throws IOException, TimeoutException {
        // plan 8: "Save" chosen, saving failed - the check box stayed switched although the folder wasn't read again;
        // since plan 12 only leaving out the subfolders asks (their files leave the list), including them reads only
        // the new files
        TestFiles.image(dir, "a.jpg");
        final Path b = TestFiles.image(Files.createDirectory(dir.resolve("sub")), "b.jpg");
        final CheckBox check = robot.lookup("#includeSubfoldersCheck").queryAs(CheckBox.class);
        robot.interact(() -> {
            check.setSelected(true);
            controller.loadFolder(dir, true);
        });
        UiTestSupport.waitUntilIdle(controller);
        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
        robot.interact(() -> controller.setPosition(List.of(fileNamed(table, "b.jpg")), new LatLon(46.5, 11.5), "Test"));
        // changed outside GeoTagger since loading - the file is skipped when saving
        Files.setLastModifiedTime(b, FileTime.from(Instant.now().plusSeconds(3600)));
        assertTrue(check.isSelected());

        // the question is modal - the click mustn't wait for it to close
        WaitForAsyncUtils.asyncFx(check::fire);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> robot.lookup(".dialog-pane").tryQuery().isPresent());
        final DialogPane question = robot.lookup(".dialog-pane").queryAs(DialogPane.class);
        final Button save = question.getButtonTypes().stream().filter(type -> "Save".equals(type.getText()))
                .map(type -> (Button) question.lookupButton(type)).findFirst().orElseThrow();
        robot.interact(save::fire);
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> robot.lookup(".dialog-pane").queryAll().stream()
                .anyMatch(pane -> ((DialogPane) pane).getHeaderText() != null
                        && ((DialogPane) pane).getHeaderText().contains("Not all files were saved")));
        final DialogPane warning = robot.lookup(".dialog-pane").queryAll().stream().map(DialogPane.class::cast)
                .filter(pane -> pane.getHeaderText() != null && pane.getHeaderText().contains("Not all files were saved"))
                .findFirst().orElseThrow();
        robot.interact(() -> ((Button) warning.lookupButton(ButtonType.OK)).fire());
        UiTestSupport.waitUntilIdle(controller);

        assertTrue(check.isSelected());
        assertEquals(2, table.getItems().size());
    }

    @Test
    void fontIs11Pixels(FxRobot robot) {
        assertEquals(11.0, robot.lookup("#statusLabel").queryAs(Label.class).getFont().getSize(), 0.01);
        assertEquals(11.0, robot.lookup("#mediaTable .column-header .label").queryAs(Label.class).getFont().getSize(), 0.01);
    }

    @Test
    void imageInfoTabKeepsTheMap(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);
        UiTestSupport.waitUntilMapReady(controller);
        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
        robot.interact(() -> table.getSelectionModel().clearAndSelect(table.getItems().indexOf(fileNamed(table, "a.jpg"))));
        final TabPane tabs = robot.lookup("#infoTabs").queryAs(TabPane.class);
        final Object markers = mapScript("geoMarkerCount()");

        robot.interact(() -> tabs.getSelectionModel().select(tabs.getTabs().stream()
                .filter(tab -> "imageInfoTab".equals(tab.getId())).findFirst().orElseThrow()));
        @SuppressWarnings("unchecked")
        final TableView<Map.Entry<String, String>> info = robot.lookup("#imageInfoPane .table-view").queryAs(TableView.class);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> info.getItems().stream().anyMatch(row -> "Meran".equals(row.getValue())));

        robot.interact(() -> tabs.getSelectionModel().select(tabs.getTabs().stream()
                .filter(tab -> "mapTab".equals(tab.getId())).findFirst().orElseThrow()));
        // no waiting for the map to load again
        assertEquals(markers, mapScript("geoMarkerCount()"));
    }

    private Object mapScript(String script) {
        return WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(
                () -> controller.mapPane().mapView().getWebView().getEngine().executeScript(script)));
    }

    private static MediaFile fileNamed(TableView<MediaFile> table, String name) {
        return table.getItems().stream()
                .filter(file -> file.path().getFileName().toString().equals(name))
                .findFirst().orElseThrow();
    }

    @Test
    void startShowsAnEmptyList(FxRobot robot) {
        assertEquals("GeoTagger", stage.getTitle());
        assertEquals("Coordinates", robot.lookup("#filter-coordinates").queryButton().getText());
        assertFalse(robot.lookup("#openFolderButton").query().isDisabled());
        assertTrue(robot.lookup("#mediaTable").queryTableView().getItems().isEmpty());
    }

    @Test
    void oldColumnSettingsAreIgnored(FxRobot robot) {
        // the old width of the 3rd column (45) would make the coordinates unreadable
        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
        final TableColumn<MediaFile, ?> coordinates = table.getColumns().stream()
                .filter(column -> "coordinatesColumn".equals(column.getId())).findFirst().orElseThrow();
        assertTrue(coordinates.getWidth() > 100, "width " + coordinates.getWidth());
    }

    @Test
    void valueColumnsShowTheirHeaders(FxRobot robot) {
        final String[][] headers = {{"coordinatesColumn", "Coordinates"}, {"altitudeColumn", "Altitude"},
            {"cityColumn", "City"}, {"timeOffsetColumn", "Time zone"}};
        for (String[] header : headers) {
            // the text actually drawn - a column too narrow shows "..." or nothing
            final Text shown = robot.lookup("#" + header[0] + " .label .text").queryAs(Text.class);
            assertEquals(header[1], shown.getText());
        }
        // user feedback: "Code" showed only "..."
        for (String table : List.of("#mediaTable", "#trackPoints")) {
            final List<String> shown = robot.lookup(table + " .column-header .label .text").queryAllAs(Text.class).stream()
                    .map(Text::getText).toList();
            assertTrue(shown.stream().noneMatch(text -> text.endsWith("...")), table + ": " + shown);
        }
    }

    @Test
    void loadingFolderFillsListAndCounts(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);

        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
        assertEquals(3, table.getItems().size());
        assertEquals("3 files (1 with coordinates) - 1 selected", robot.lookup("#statusLabel").queryAs(Label.class).getText());
        // filters since plan 7: the count shows with a value set
        assertEquals("Coordinates", robot.lookup("#filter-coordinates").queryButton().getText());
        robot.interact(robot.lookup("#filter-coordinates").queryButton()::fire);
        assertEquals("Without coordinates", robot.lookup("#filter-coordinates").queryButton().getText());
        assertEquals("2 of 3 files", robot.lookup("#filterResult").queryAs(Label.class).getText());
        robot.interact(robot.lookup("#filterReset").queryButton()::fire);
        // columns aren't nodes - found via the table, the cell data is the shown text
        assertEquals("N46°30'0.00\"; E11°30'0.00\"", cellData(table, "coordinatesColumn", "a.jpg"));
        assertEquals("", cellData(table, "coordinatesColumn", "b.jpg"));
        assertEquals("Meran", cellData(table, "cityColumn", "a.jpg"));
    }

    private static Object cellData(TableView<MediaFile> table, String columnId, String fileName) {
        final TableColumn<MediaFile, ?> column = table.getColumns().stream()
                .filter(candidate -> columnId.equals(candidate.getId())).findFirst().orElseThrow();
        return column.getCellData(fileNamed(table, fileName));
    }

    @Test
    void loadingTwiceKeepsOnlyTheSecondFolder(FxRobot robot) throws IOException, TimeoutException, InterruptedException {
        final Path first = Files.createDirectory(dir.resolve("first"));
        final Path second = Files.createDirectory(dir.resolve("second"));
        for (int i = 0; i < 120; i++) {
            TestFiles.image(first, String.format("f%03d.jpg", i));
        }
        TestFiles.image(second, "s.jpg");
        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();

        robot.interact(() -> {
            controller.loadFolder(first, false);
            controller.loadFolder(second, false);
        });
        WaitForAsyncUtils.waitFor(30, TimeUnit.SECONDS, () -> !controller.isBusy()
                && table.getItems().stream().anyMatch(file -> file.path().getFileName().toString().equals("s.jpg")));
        // late chunks of the first folder would arrive now
        Thread.sleep(500);
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(List.of("s.jpg"), table.getItems().stream().map(file -> file.path().getFileName().toString()).toList());
    }

    @Test
    void smallPreviewsAreNotEnlarged(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);
        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
        final MediaFile file = fileNamed(table, "b.jpg");
        robot.interact(() -> table.getSelectionModel().clearAndSelect(table.getItems().indexOf(file)));

        // e.g. the 160 x 120 thumbnail of a video - scaled up it only gets blurred
        final ImageView preview = robot.lookup("#previewPane .image-view").queryAs(ImageView.class);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS,
                () -> preview.getImage() != null && preview.getImage().getProgress() >= 1.0);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(16.0, preview.getLayoutBounds().getWidth(), 0.5);
    }

    @Test
    void filterShowsOnlyMatchingFiles(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);

        UiTestSupport.fireButton(robot, "#filter-coordinates");
        assertEquals(2, robot.lookup("#mediaTable").queryTableView().getItems().size());

        UiTestSupport.fireButton(robot, "#filterReset");
        assertEquals(3, robot.lookup("#mediaTable").queryTableView().getItems().size());
    }
}
