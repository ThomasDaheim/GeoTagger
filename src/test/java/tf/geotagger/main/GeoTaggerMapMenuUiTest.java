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
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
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
import tf.geotagger.edit.FieldText;
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.metadata.TestFiles;
import tf.geotagger.model.MediaFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI tests of the context menu of the map and the image info popup (plan 9) - menu items are fired, the map is checked
 * with JavaScript.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerMapMenuUiTest {
    // about 1 m of latitude in degrees
    private static final double METER = 1 / 111_195.0;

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

    // the text of the clipboard is put back after each test - on the screen it is the user's (plan 12)
    private String clipboardBefore;

    @BeforeEach
    void saveClipboard() {
        clipboardBefore = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> Clipboard.getSystemClipboard().getString()));
    }

    @AfterEach
    void restoreClipboard() {
        if (clipboardBefore != null) {
            WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> {
                final ClipboardContent content = new ClipboardContent();
                content.putString(clipboardBefore);
                return Clipboard.getSystemClipboard().setContent(content);
            }));
        }
    }

    private static String clipboard() {
        return WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> Clipboard.getSystemClipboard().getString()));
    }

    // the map menu of a right click on the marker of this file - its item with this id
    private MenuItem markerItem(MediaFile file, String id) {
        final ContextMenu menu = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(
                () -> controller.mapPane().mapMenuFor(new LatLon(file.latitude(), file.longitude()), file)));
        return find(menu.getItems(), id);
    }

    @Test
    void markerMenuCopiesCoordinates(FxRobot robot) throws TimeoutException {
        // plan 12: the marker's file, even if another one is selected
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6});
        selectOnly(robot, "b.jpg");

        fire(robot, markerItem(fileNamed(robot, "a.jpg"), "mapCopyCoordinatesItem"));

        assertEquals("46.500000, 11.500000", clipboard());
    }

    @Test
    void markerMenuCopiesImageData(FxRobot robot) throws TimeoutException {
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6});
        selectOnly(robot, "b.jpg");

        fire(robot, markerItem(fileNamed(robot, "a.jpg"), "mapCopyImageDataItem"));

        final String text = clipboard();
        assertTrue(text.startsWith("GeoTagger") && text.contains("City: Meran"), text);
    }

    @Test
    void emptyMapHasNoCopyItems(FxRobot robot) throws TimeoutException {
        loadImages(robot, new double[] {46.5, 11.5});

        assertFalse(item(new LatLon(40.0, 5.0), "mapCopyCoordinatesItem").isVisible());
        assertFalse(item(new LatLon(40.0, 5.0), "mapCopyImageDataItem").isVisible());
        assertTrue(markerItem(fileNamed(robot, "a.jpg"), "mapCopyCoordinatesItem").isVisible());
    }

    @Test
    void mapMenuPastesToTheSelectedFiles(FxRobot robot) throws TimeoutException {
        // manual check 28.11.2026: "Paste data" in the map menu too, like in the file list - for the selected files
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6}, new double[] {46.7, 11.7});
        WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> {
            final ClipboardContent content = new ClipboardContent();
            content.putString("41.9, 12.5");
            return Clipboard.getSystemClipboard().setContent(content);
        }));
        selectOnly(robot);
        assertTrue(item(new LatLon(40.0, 5.0), "mapPasteDataItem").isDisable());
        selectOnly(robot, "a.jpg", "b.jpg");

        final MenuItem paste = item(new LatLon(40.0, 5.0), "mapPasteDataItem");
        assertEquals("Paste data to 2 files", paste.getText());
        fire(robot, paste);

        for (String name : List.of("a.jpg", "b.jpg")) {
            assertEquals(41.9, fileNamed(robot, name).latitude(), 1e-9, name);
            assertEquals(12.5, fileNamed(robot, name).longitude(), 1e-9, name);
        }
        assertEquals(46.7, fileNamed(robot, "c.jpg").latitude(), 1e-9);
    }

    // the id of the marker at the middle of the element the script returns - like a right click there
    private Optional<String> markerIdAt(String elementCenterScript) {
        final String center = String.valueOf(js(elementCenterScript));
        final String[] xy = center.split(",");
        return WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> controller.mapPane().mapView()
                .markerIdAt(Double.parseDouble(xy[0]), Double.parseDouble(xy[1]))));
    }

    @Test
    void markerIdAtFindsTheMarker(FxRobot robot) throws TimeoutException {
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6});
        selectOnly(robot);
        js("myMap.setView([46.55, 11.55], 10, {animate: false})");
        final MediaFile a = fileNamed(robot, "a.jpg");
        final String id = MapMarkers.id(a).replace("\\", "\\\\").replace("'", "\\'");

        assertEquals(Optional.of(MapMarkers.id(a)), markerIdAt("geoMarkerIconCenter('" + id + "').join(',')"));
        assertEquals(Optional.empty(), markerIdAt("[myMap.getSize().x / 2, myMap.getSize().y - 80].join(',')"));
    }

    @Test
    void clusterHasNoCopyItems(FxRobot robot) throws TimeoutException {
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.5 + 5 * METER, 11.5});
        selectOnly(robot);
        js("myMap.setView([46.5, 11.5], 10, {animate: false})");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> Boolean.TRUE.equals(js("document.querySelector('.marker-cluster') !== null")));

        assertEquals(Optional.empty(), markerIdAt("(function () { var r = document.querySelector('.marker-cluster')"
                + ".getBoundingClientRect(); return [r.left + r.width / 2, r.top + r.height / 2].join(','); })()"));
    }

    // files at these positions (latitude, longitude), a.jpg in Meran
    private void loadImages(FxRobot robot, double[]... positions) throws TimeoutException {
        try (ExifTool tool = new ExifTool(exifTool)) {
            for (int i = 0; i < positions.length; i++) {
                final Path file = TestFiles.image(dir, (char) ('a' + i) + ".jpg");
                tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=" + Math.abs(positions[i][0]),
                        "-GPS:GPSLatitudeRef#=" + (positions[i][0] < 0 ? "S" : "N"),
                        "-GPS:GPSLongitude#=" + Math.abs(positions[i][1]), "-GPS:GPSLongitudeRef#=" + (positions[i][1] < 0 ? "W" : "E"),
                        "-XMP-photoshop:City=" + (i == 0 ? "Meran" : "Other"), file.toString()));
            }
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
        UiTestSupport.waitUntilMapReady(controller);
    }

    private Object js(String script) {
        return WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(
                () -> controller.mapPane().mapView().getWebView().getEngine().executeScript(script)));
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

    // the menu as a right click at this position opens it - its item with this id
    private MenuItem item(LatLon position, String id) {
        final ContextMenu menu = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> controller.mapPane().mapMenuFor(position)));
        return find(menu.getItems(), id);
    }

    private static MenuItem find(List<MenuItem> items, String id) {
        for (MenuItem item : items) {
            if (id.equals(item.getId())) {
                return item;
            }
            if (item instanceof Menu menu) {
                final MenuItem inner = find(menu.getItems(), id);
                if (inner != null) {
                    return inner;
                }
            }
        }
        throw new AssertionError("No menu item " + id);
    }

    private static void fire(FxRobot robot, MenuItem item) {
        assertFalse(item.isDisable(), item.getId() + " is disabled");
        robot.interact(item::fire);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private boolean shows(double latitude, double longitude) {
        return Boolean.TRUE.equals(js("myMap.getBounds().contains([" + latitude + ", " + longitude + "])"));
    }

    @Test
    void zoomToAllAndToSelected(FxRobot robot) throws TimeoutException {
        loadImages(robot, new double[] {48.14, 11.58}, new double[] {36.1, -115.17});
        selectOnly(robot, "a.jpg");

        fire(robot, item(new LatLon(48.14, 11.58), "zoomToSelectedItem"));
        assertTrue(shows(48.14, 11.58));
        assertFalse(shows(36.1, -115.17));

        fire(robot, item(new LatLon(48.14, 11.58), "zoomToAllItem"));
        assertTrue(shows(48.14, 11.58) && shows(36.1, -115.17));
    }

    @Test
    void showImageInfoOpensThePopup(FxRobot robot) throws TimeoutException {
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6});
        selectOnly(robot, "a.jpg");

        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));

        assertEquals(Boolean.TRUE, js("geoPopupOpen()"));
        final String text = (String) js("document.querySelector('.leaflet-popup-content').textContent");
        assertTrue(text.contains("a.jpg") && text.contains("Meran"), text);
        // several files selected: which one?
        selectOnly(robot, "a.jpg", "b.jpg");
        assertTrue(item(new LatLon(46.5, 11.5), "showImageInfoItem").isDisable());
    }

    // the current popup - a closed one fades out and stays in the page for a moment
    private String popupText() {
        return (String) js("geoPopup.getContent().textContent");
    }

    @Test
    void popupFollowsTheSelection(FxRobot robot) throws TimeoutException {
        // manual check of plan 9: the open popup always shows the selected file - several selected (e.g. by its
        // links) leave it as it is
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6});
        selectOnly(robot, "a.jpg");
        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));

        selectOnly(robot, "b.jpg");
        assertEquals(Boolean.TRUE, js("geoPopupOpen()"));
        assertTrue(popupText().contains("b.jpg"), popupText());

        robot.interact(() -> table(robot).getSelectionModel().select(fileNamed(robot, "a.jpg")));
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(Boolean.TRUE, js("geoPopupOpen()"));
        assertTrue(popupText().contains("b.jpg"), popupText());
    }

    @Test
    void popupShowsCameraAndExposure(FxRobot robot) throws TimeoutException {
        // plan 10: camera and exposure below the place
        final Path file = TestFiles.image(dir, "a.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.5", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", "-IFD0:Make=Canon", "-IFD0:Model=Canon EOS 70D",
                    "-ExifIFD:FNumber#=7.1", "-ExifIFD:ExposureTime#=0.0003125", "-ExifIFD:ISO#=1600",
                    "-ExifIFD:FocalLength#=50", file.toString()));
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
        UiTestSupport.waitUntilMapReady(controller);
        selectOnly(robot, "a.jpg");

        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));

        final String text = popupText();
        assertTrue(text.contains("Canon EOS 70D") && !text.contains("Canon Canon"), text);
        assertTrue(text.contains("1/3200 s, f/7.1, ISO 1600"), text);
        assertTrue(text.contains("50 mm"), text);
    }

    @Test
    void popupClosesForAFileWithoutCoordinates(FxRobot robot) throws IOException, TimeoutException {
        TestFiles.image(dir, "z.jpg");
        loadImages(robot, new double[] {46.5, 11.5});
        selectOnly(robot, "a.jpg");
        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));

        selectOnly(robot, "z.jpg");

        assertEquals(Boolean.FALSE, js("geoPopupOpen()"));
    }

    // a click in the page like the user's - Leaflet handles it like a mouse click on that element
    private void clickInMap(String elementScript) {
        js(elementScript + ".click()");
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void clickOnAMarkerMovesThePopup(FxRobot robot) throws TimeoutException {
        // manual check of plan 10: the click on the marker selects its file - the popup goes with it
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6});
        selectOnly(robot, "a.jpg");
        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));
        js("myMap.setView([46.55, 11.55], 10, {animate: false})");

        clickInMap(marker(fileNamed(robot, "b.jpg")) + "._icon");

        assertEquals(List.of("b.jpg"), selectedNames(robot));
        assertEquals(Boolean.TRUE, js("geoPopupOpen()"));
        assertTrue(popupText().contains("b.jpg"), popupText());
    }

    @Test
    void clickOnAClusterKeepsThePopup(FxRobot robot) throws TimeoutException {
        // manual check of plan 10: opening a cluster to get to a file doesn't close the popup
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6}, new double[] {46.6 + 5 * METER, 11.6});
        selectOnly(robot, "a.jpg");
        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));
        js("myMap.setView([46.55, 11.55], 10, {animate: false})");

        clickInMap("document.querySelector('.marker-cluster')");

        assertEquals(Boolean.TRUE, js("geoPopupOpen()"));
    }

    @Test
    void clickOnTheEmptyMapClosesThePopup(FxRobot robot) throws TimeoutException {
        loadImages(robot, new double[] {46.5, 11.5});
        selectOnly(robot, "a.jpg");
        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));

        clickInMap("myMap.getContainer()");

        assertEquals(Boolean.FALSE, js("geoPopupOpen()"));
    }

    @Test
    void closedPopupStaysClosed(FxRobot robot) throws TimeoutException {
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6});
        selectOnly(robot, "a.jpg");
        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));
        js("myMap.closePopup()");

        selectOnly(robot, "b.jpg");

        assertEquals(Boolean.FALSE, js("geoPopupOpen()"));
    }

    @Test
    void popupOpensForAClusteredFile(FxRobot robot) throws TimeoutException {
        // plan 9: the popup opens at the file's position, also while its marker is in a cluster
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.5 + 5 * METER, 11.5});
        selectOnly(robot);
        js("myMap.setView([46.5, 11.5], 10, {animate: false})");
        // plan 11: the marker really is in a cluster right now
        final String marker = marker(fileNamed(robot, "b.jpg"));
        // the cluster plugin clusters after the zoom has ended
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> Boolean.TRUE.equals(js("geoCluster.getVisibleParent(" + marker + ") !== " + marker)));

        robot.interact(() -> controller.mapPane().showPopup(fileNamed(robot, "b.jpg"),
                new MapPopup("b.jpg", List.of(), List.of())));

        assertEquals(Boolean.TRUE, js("geoPopupOpen()"));
    }

    // the marker of a file in JavaScript
    private static String marker(MediaFile file) {
        return "geoMarkers['" + MapMarkers.id(file).replace("\\", "\\\\").replace("'", "\\'") + "']";
    }

    @Test
    void refreshOfAnUnchangedPopupLeavesTheMap(FxRobot robot) throws TimeoutException {
        // final review of plan 11: the user panned away from the popup - a change of another file mustn't pan back
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6});
        selectOnly(robot, "a.jpg");
        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));
        js("myMap.setView([47.5, 12.5], 12, {animate: false})");

        js(marker(fileNamed(robot, "b.jpg")) + ".setLatLng([46.65, 11.65]).fire('dragend')");
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(47.5, ((Number) js("myMap.getCenter().lat")).doubleValue(), 1e-3);
        assertEquals(12.5, ((Number) js("myMap.getCenter().lng")).doubleValue(), 1e-3);
        assertEquals(Boolean.TRUE, js("geoPopupOpen()"));
    }

    @Test
    void popupShowsTheNewValues(FxRobot robot) throws TimeoutException {
        // plan 11: dragging the marker of the popup's file moves the popup with its new coordinates; dragging another
        // marker leaves the popup at its file
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.6, 11.6});
        selectOnly(robot, "a.jpg");
        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));

        js(marker(fileNamed(robot, "a.jpg")) + ".setLatLng([46.55, 11.55]).fire('dragend')");
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(popupText().contains(FieldText.formatCoordinates(46.55, 11.55)), popupText());

        js(marker(fileNamed(robot, "b.jpg")) + ".setLatLng([46.65, 11.65]).fire('dragend')");
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(Boolean.TRUE, js("geoPopupOpen()"));
        assertTrue(popupText().contains("a.jpg") && popupText().contains(FieldText.formatCoordinates(46.55, 11.55)), popupText());
    }

    @Test
    void popupLinkSelectsNearby(FxRobot robot) throws TimeoutException {
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.5 + 30 * METER, 11.5}, new double[] {46.5 + 5000 * METER, 11.5});
        selectOnly(robot, "a.jpg");
        fire(robot, item(new LatLon(46.5, 11.5), "showImageInfoItem"));

        js("document.querySelector('[data-link=\"radius-50\"]').click()");
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(List.of("a.jpg", "b.jpg"), selectedNames(robot));
    }

    @Test
    void mapMenuSelectsNearbyTheClickedPosition(FxRobot robot) throws TimeoutException {
        loadImages(robot, new double[] {46.5, 11.5}, new double[] {46.5 + 30 * METER, 11.5}, new double[] {46.5 + 5000 * METER, 11.5});
        selectOnly(robot);

        fire(robot, item(new LatLon(46.5, 11.5), "mapSelectNearby100"));

        assertEquals(List.of("a.jpg", "b.jpg"), selectedNames(robot));
    }
}
