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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.event.Event;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.PickResult;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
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
import tf.geotagger.model.MediaFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI tests of the context menu of the file list (plan 9) - the menu items are fired, not clicked; the clipboard is
 * restored afterwards, Explorer and the default application are fakes.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerContextMenuUiTest {
    private static final double DELTA = 1e-6;
    // about 1 m of latitude in degrees
    private static final double METER = 1 / 111_195.0;

    private static Path exifTool;

    @TempDir
    Path dir;

    private GeoTaggerManager manager;
    private GeoTagger controller;
    private final Map<DataFormat, Object> clipboardBefore = new HashMap<>();
    private final List<Path> shown = new ArrayList<>();
    private final List<Path> opened = new ArrayList<>();

    @BeforeAll
    static void requireExifTool() {
        exifTool = ExifToolTestSupport.require();
    }

    @Start
    void start(Stage stage) throws IOException {
        UiTestSupport.preparePreferences(exifTool);
        manager = UiTestSupport.start(stage);
        controller = manager.controller();
        controller.setDesktopActions(shown::add, opened::add);
        // plan 11: everything the clipboard holds, not only text - e.g. an image or files copied in Explorer
        final Clipboard clipboard = Clipboard.getSystemClipboard();
        for (DataFormat format : clipboard.getContentTypes()) {
            final Object content = clipboard.getContent(format);
            if (content != null) {
                clipboardBefore.put(format, content);
            }
        }
    }

    @AfterEach
    void restoreClipboard() {
        WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> {
            if (!clipboardBefore.isEmpty()) {
                final ClipboardContent content = new ClipboardContent();
                content.putAll(clipboardBefore);
                if (!Clipboard.getSystemClipboard().setContent(content) && clipboardBefore.containsKey(DataFormat.PLAIN_TEXT)) {
                    // a format the system doesn't take back - at least the text
                    final ClipboardContent text = new ClipboardContent();
                    text.putString((String) clipboardBefore.get(DataFormat.PLAIN_TEXT));
                    Clipboard.getSystemClipboard().setContent(text);
                }
            }
            return null;
        }));
    }

    @Stop
    void stop() {
        manager.stop();
    }

    // a.jpg at 46.5 / 11.5 in Meran, b.jpg and c.png without coordinates
    private void loadThreeImages(FxRobot robot) throws TimeoutException {
        final Path a = TestFiles.image(dir, "a.jpg");
        TestFiles.image(dir, "b.jpg");
        TestFiles.image(dir, "c.png");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.5", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", "-XMP-photoshop:City=Meran", a.toString()));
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

    private static List<String> selectedNames(FxRobot robot) {
        return table(robot).getSelectionModel().getSelectedItems().stream()
                .map(file -> file.path().getFileName().toString()).sorted().toList();
    }

    // the menu as a right click on the file's row opens it - its item with this id
    private MenuItem item(FxRobot robot, String fileName, String id) {
        final MediaFile file = fileNamed(robot, fileName);
        final ContextMenu menu = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> controller.fileMenuFor(file)));
        return find(menu.getItems(), id);
    }

    // plan 11: a wrong id is a clear failure, not a NullPointerException later
    private static MenuItem find(List<MenuItem> items, String id) {
        final MenuItem item = findOrNull(items, id);
        if (item == null) {
            throw new AssertionError("No menu item " + id);
        }
        return item;
    }

    private static MenuItem findOrNull(List<MenuItem> items, String id) {
        for (MenuItem item : items) {
            if (id.equals(item.getId())) {
                return item;
            }
            if (item instanceof Menu menu) {
                final MenuItem inner = findOrNull(menu.getItems(), id);
                if (inner != null) {
                    return inner;
                }
            }
        }
        return null;
    }

    private static void fire(FxRobot robot, MenuItem item) {
        assertFalse(item.isDisable(), item.getId() + " is disabled");
        robot.interact(item::fire);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static String clipboard() {
        return WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> Clipboard.getSystemClipboard().getString()));
    }

    private static void setClipboard(String text) {
        WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> {
            final ClipboardContent content = new ClipboardContent();
            content.putString(text);
            return Clipboard.getSystemClipboard().setContent(content);
        }));
    }

    private static String status(FxRobot robot) {
        return robot.lookup("#statusLabel").queryAs(Label.class).getText();
    }

    @Test
    void copyCoordinates(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);

        fire(robot, item(robot, "a.jpg", "copyCoordinatesItem"));

        assertEquals("46.500000, 11.500000", clipboard());
        assertTrue(item(robot, "b.jpg", "copyCoordinatesItem").isDisable());
    }

    @Test
    void copyImageDataHasTheBlockAndTheTags(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);
        setClipboard("");

        fire(robot, item(robot, "a.jpg", "copyImageDataItem"));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> clipboard() != null && clipboard().contains("GPS:GPSLatitude"));

        final String text = clipboard();
        assertTrue(text.startsWith("GeoTagger"), text);
        assertTrue(text.contains("City: Meran"), text);
    }

    @Test
    void copyImageDataDoesNotOverwriteANewerClipboard(FxRobot robot) throws Exception {
        // final review of plan 9: the tags come later - something the user copied meanwhile stays; the block is there
        // right away, a paste right after the copy doesn't take the old clipboard
        loadThreeImages(robot);
        setClipboard("");
        final MenuItem copy = item(robot, "a.jpg", "copyImageDataItem");

        final String right = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> {
            copy.fire();
            final String afterCopy = Clipboard.getSystemClipboard().getString();
            final ClipboardContent content = new ClipboardContent();
            content.putString("45.0, 9.0");
            Clipboard.getSystemClipboard().setContent(content);
            return afterCopy;
        }));
        controller.clipboardReaderIdle().get(10, TimeUnit.SECONDS);
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(right != null && right.startsWith("GeoTagger"), right);
        assertEquals("45.0, 9.0", clipboard());
    }

    @Test
    void pasteSetsTheFieldsAsOneUndoStep(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);
        setClipboard("45.535, 9.233");
        selectOnly(robot, "b.jpg", "c.png");

        fire(robot, item(robot, "b.jpg", "pasteDataItem"));

        for (String name : List.of("b.jpg", "c.png")) {
            assertEquals(45.535, fileNamed(robot, name).latitude(), DELTA);
            assertEquals(9.233, fileNamed(robot, name).longitude(), DELTA);
        }
        robot.interact(() -> robot.lookup("#undoButton").queryButton().fire());
        assertNull(fileNamed(robot, "b.jpg").latitude());
        assertNull(fileNamed(robot, "c.png").latitude());
    }

    @Test
    void pasteCentersTheMapOnThePastedPosition(FxRobot robot) throws TimeoutException {
        // manual check of plan 9: after pasting, the map shows where the files are now
        loadThreeImages(robot);
        UiTestSupport.waitUntilMapReady(controller);
        setClipboard("45.535, 9.233");
        selectOnly(robot, "b.jpg", "c.png");

        fire(robot, item(robot, "b.jpg", "pasteDataItem"));

        assertEquals(45.535, ((Number) js("myMap.getCenter().lat")).doubleValue(), 0.05);
        assertEquals(9.233, ((Number) js("myMap.getCenter().lng")).doubleValue(), 0.05);
    }

    private Object js(String script) {
        return WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(
                () -> controller.mapPane().mapView().getWebView().getEngine().executeScript(script)));
    }

    @Test
    void pasteOfImageDataSetsThePlace(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);
        setClipboard("");
        fire(robot, item(robot, "a.jpg", "copyImageDataItem"));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> clipboard() != null && clipboard().contains("GPS:GPSLatitude"));
        selectOnly(robot, "b.jpg");

        fire(robot, item(robot, "b.jpg", "pasteDataItem"));

        final MediaFile b = fileNamed(robot, "b.jpg");
        assertEquals("Meran", b.text(tf.geotagger.model.Field.CITY));
        assertEquals(46.5, b.latitude(), DELTA);
        assertEquals(11.5, b.longitude(), DELTA);
    }

    @Test
    void pasteWithoutCoordinatesChangesNothing(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);
        setClipboard("Hallo");
        selectOnly(robot, "b.jpg");

        fire(robot, item(robot, "b.jpg", "pasteDataItem"));

        assertEquals("Nothing to paste - the clipboard has no coordinates", status(robot));
        assertTrue(robot.lookup("#undoButton").queryButton().isDisable());
    }

    @Test
    void pasteOfABlockWithAnInvalidValueSaysWhich(FxRobot robot) throws TimeoutException {
        // plan 11: the coordinates are there - the message names the value that can't be read
        loadThreeImages(robot);
        setClipboard("GeoTagger\nCoordinates: 46.5, 11.5\nAltitude: hoch\n");
        selectOnly(robot, "b.jpg");

        fire(robot, item(robot, "b.jpg", "pasteDataItem"));

        assertEquals("Nothing to paste - the image data block has an invalid value: Altitude", status(robot));
    }

    @Test
    void keyboardOpensTheContextMenu(FxRobot robot) throws TimeoutException {
        // plan 11: Shift+F10 or the menu key - the menu of the focused file
        loadThreeImages(robot);
        final TableView<MediaFile> table = table(robot);
        final ContextMenu menu = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> controller.fileMenuFor(fileNamed(robot, "a.jpg"))));
        final MenuItem copy = find(menu.getItems(), "copyCoordinatesItem");
        assertFalse(copy.isDisable());

        robot.interact(() -> {
            table.getSelectionModel().clearAndSelect(table.getItems().indexOf(fileNamed(robot, "b.jpg")));
            table.requestFocus();
            Event.fireEvent(table, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, 10, 10, 0, 0, true,
                    new PickResult(table, 10, 10)));
        });
        WaitForAsyncUtils.waitForFxEvents();

        try {
            assertTrue(menu.isShowing());
            // b.jpg has no coordinates
            assertTrue(copy.isDisable());
        } finally {
            robot.interact(menu::hide);
        }
    }

    @Test
    void shiftF10FromWindowsOpensTheContextMenu(FxRobot robot) throws TimeoutException {
        // manual check 25.11.2026: Shift+F10 opened nothing - here the keys come from Windows, not from an event fired
        // in JavaFX; only on the screen (uiTestScreen), Monocle has no Windows keyboard
        Assumptions.assumeFalse("Monocle".equals(System.getProperty("glass.platform")), "needs the Windows keyboard");
        loadThreeImages(robot);
        final TableView<MediaFile> table = table(robot);
        final ContextMenu menu = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> controller.fileMenuFor(fileNamed(robot, "a.jpg"))));
        final List<String> events = new ArrayList<>();
        robot.interact(() -> {
            table.getScene().addEventFilter(ContextMenuEvent.ANY, event -> events.add("menu " + event.isKeyboardTrigger()
                    + " " + event.getTarget()));
            table.getScene().addEventFilter(KeyEvent.KEY_PRESSED, event -> events.add("key " + event.getCode()
                    + " " + event.getTarget()));
        });
        // a real click: Windows gives the window of another process the keyboard only after a click
        final int index = table.getItems().indexOf(fileNamed(robot, "b.jpg"));
        robot.clickOn(robot.lookup(".table-row-cell").match(node -> ((TableRow<?>) node).getIndex() == index).queryAs(TableRow.class));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(table.isFocused(), "the list has the focus");

        robot.push(KeyCode.SHIFT, KeyCode.F10);

        try {
            WaitForAsyncUtils.waitFor(3, TimeUnit.SECONDS, menu::isShowing);
        } catch (TimeoutException ex) {
            throw new AssertionError("no menu - events: " + events, ex);
        } finally {
            robot.interact(menu::hide);
        }
    }

    @Test
    void invertSelection(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);
        selectOnly(robot, "a.jpg");

        fire(robot, item(robot, "a.jpg", "invertSelectionItem"));

        assertEquals(List.of("b.jpg", "c.png"), selectedNames(robot));
    }

    @Test
    void selectNearby(FxRobot robot) throws TimeoutException {
        final Path a = TestFiles.image(dir, "a.jpg");
        final Path d = TestFiles.image(dir, "d.jpg");
        final Path e = TestFiles.image(dir, "e.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            for (Object[] file : new Object[][] {{a, 46.5}, {d, 46.5 + 30 * METER}, {e, 46.5 + 5000 * METER}}) {
                tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=" + file[1], "-GPS:GPSLatitudeRef#=N",
                        "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", file[0].toString()));
            }
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);

        fire(robot, item(robot, "a.jpg", "selectNearby50"));

        assertEquals(List.of("a.jpg", "d.jpg"), selectedNames(robot));
    }

    @Test
    void desktopActionsGetThePath(FxRobot robot) throws TimeoutException {
        loadThreeImages(robot);

        fire(robot, item(robot, "b.jpg", "openFileItem"));
        final MenuItem explorer = item(robot, "b.jpg", "showInExplorerItem");
        if (explorer.isVisible()) {
            fire(robot, explorer);
            assertEquals(List.of(dir.resolve("b.jpg")), shown);
        }

        assertEquals(List.of(dir.resolve("b.jpg")), opened);
    }
}
