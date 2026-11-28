/*
 *  Copyright (c) 2014ff Thomas Feuster
 *  All rights reserved.
 *
 *  Redistribution and use in source and binary forms, with or without
 *  modification, are permitted provided that the following conditions
 *  are met:
 *  1. Redistributions of source code must retain the above copyright
 *     notice, this list of conditions and the following disclaimer.
 *  2. Redistributions in binary form must reproduce the above copyright
 *     notice, this list of conditions and the following disclaimer in the
 *     documentation and/or other materials provided with the distribution.
 *  3. The name of the author may not be used to endorse or promote products
 *     derived from this software without specific prior written permission.
 *
 *  THIS SOFTWARE IS PROVIDED BY THE AUTHOR ``AS IS'' AND ANY EXPRESS OR
 *  IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES
 *  OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 *  IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR ANY DIRECT, INDIRECT,
 *  INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT
 *  NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 *  DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 *  THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 *  (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF
 *  THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package tf.geotagger.main;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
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
import tf.geo.service.Place;
import tf.geo.service.ReverseGeocoder;
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.metadata.TestFiles;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI tests of the help button (plan 13) - the browser is a fake, no page is opened.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerHelpUiTest {
    private static Path exifTool;

    @TempDir
    Path dir;

    private GeoTaggerManager manager;
    private GeoTagger controller;
    private final List<String> opened = new ArrayList<>();

    @BeforeAll
    static void requireExifTool() {
        exifTool = ExifToolTestSupport.require();
    }

    @Start
    void start(Stage stage) throws IOException {
        UiTestSupport.preparePreferences(exifTool);
        manager = UiTestSupport.start(stage);
        controller = manager.controller();
        controller.setOpenUrl(opened::add);
    }

    @Stop
    void stop() {
        manager.stop();
    }

    private static MenuItem helpItem(FxRobot robot, String id) {
        final MenuButton help = robot.lookup("#helpButton").queryAs(MenuButton.class);
        return help.getItems().stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
    }

    private static void fire(FxRobot robot, MenuItem item) {
        assertFalse(item.isDisable(), item.getId() + " is disabled");
        robot.interact(item::fire);
        WaitForAsyncUtils.waitForFxEvents();
    }

    // F1 as if pressed while this node has the focus
    private static void pressF1(FxRobot robot, Node focused) {
        robot.interact(() -> {
            focused.requestFocus();
            Event.fireEvent(focused, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F1, false, false, false, false));
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static String text(FxRobot robot, String id) {
        return robot.lookup(id).queryAs(Label.class).getText();
    }

    private void closeAbout(FxRobot robot) {
        robot.interact(() -> robot.lookup("#aboutClose").queryAs(Button.class).fire());
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void onlineHelpOpensTheWiki(FxRobot robot) {
        fire(robot, helpItem(robot, "onlineHelpItem"));

        assertEquals(List.of(HelpLinks.WIKI_URL), opened);
    }

    @Test
    void f1OpensTheWiki(FxRobot robot) throws TimeoutException {
        pressF1(robot, robot.lookup("#mediaTable").query());
        assertEquals(List.of(HelpLinks.WIKI_URL), opened);

        // the map is a WebView - it might keep the key for itself
        UiTestSupport.waitUntilMapReady(controller);
        pressF1(robot, controller.mapPane().mapView().getWebView());
        assertEquals(List.of(HelpLinks.WIKI_URL, HelpLinks.WIKI_URL), opened);
    }

    @Test
    void aboutShowsVersionAndExifTool(FxRobot robot) {
        fire(robot, helpItem(robot, "aboutItem"));

        assertTrue(text(robot, "#aboutVersion").contains(AppInfo.version()), text(robot, "#aboutVersion"));
        final String exifToolText = text(robot, "#aboutExifTool");
        assertTrue(exifToolText.startsWith("ExifTool ") && exifToolText.contains(exifTool.toString()), exifToolText);
        closeAbout(robot);
        assertFalse(robot.lookup("#aboutClose").tryQuery().map(Node::isVisible).orElse(false));
    }

    @Test
    void aboutWithoutExifTool(FxRobot robot) {
        GeoTaggerPreferences.EXIFTOOL_PATH.put(dir.resolve("no-exiftool.exe").toString());
        robot.interact(controller::applyExifTool);

        fire(robot, helpItem(robot, "aboutItem"));

        assertEquals("ExifTool not found", text(robot, "#aboutExifTool"));
        closeAbout(robot);
    }

    @Test
    void aboutWhileBusy(FxRobot robot) throws TimeoutException {
        // review focus of plan 13: About mustn't wait for ExifTool or the running task
        final Path a = TestFiles.image(dir, "a.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=46.5", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.5", "-GPS:GPSLongitudeRef#=E", a.toString()));
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
        final CountDownLatch release = new CountDownLatch(1);
        robot.interact(() -> controller.setPlaceService(() -> new BlockingGeocoder(release)));
        UiTestSupport.fireButton(robot, "#findPlaceButton");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, controller::isBusy);
        try {
            fire(robot, helpItem(robot, "aboutItem"));

            assertTrue(robot.lookup("#aboutVersion").tryQuery().map(Node::isVisible).orElse(false));
            closeAbout(robot);
        } finally {
            release.countDown();
        }
        UiTestSupport.waitUntilIdle(controller);
    }

    // a place service that answers only once released
    private record BlockingGeocoder(CountDownLatch release) implements ReverseGeocoder {
        @Override
        public Optional<Place> reverse(LatLon position) {
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            return Optional.empty();
        }

        @Override
        public Duration minRequestInterval() {
            return Duration.ZERO;
        }

        @Override
        public String name() {
            return "Blocking";
        }
    }
}
