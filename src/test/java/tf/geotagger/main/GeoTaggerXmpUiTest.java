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
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Label;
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
import tf.geotagger.model.MediaFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI tests of the values taken from the .xmp of a file that doesn't have them itself (plan 11).
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerXmpUiTest {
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
        // the warning is a modal dialog - collected here instead (plan 11b)
        controller.setXmpWarning(warnings::add);
    }

    private final List<String> warnings = new ArrayList<>();

    @Test
    void missingValuesFromTheXmpAreWarned(FxRobot robot) throws TimeoutException {
        // plan 11b (I4): e.g. coordinates deleted in GeoTagger come back from the .xmp - not without a word
        loadFileWithXmp(robot);

        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("a.jpg") && warnings.get(0).contains("Ctrl+Z"), warnings.get(0));
    }

    @Test
    void contradictionIsWarned(FxRobot robot) throws TimeoutException {
        final Path file = TestFiles.image(dir, "b.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-GPS:GPSLatitude#=48.1", "-GPS:GPSLatitudeRef#=N",
                    "-GPS:GPSLongitude#=11.6", "-GPS:GPSLongitudeRef#=E", file.toString()));
            tool.execute(List.of("-XMP-exif:GPSLatitude#=46.5", "-XMP-exif:GPSLongitude#=11.5", "-o",
                    dir.resolve("b.xmp").toString()));
        }

        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);

        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("b.jpg") && warnings.get(0).contains("other values"), warnings.get(0));
        assertFalse(table(robot).getItems().get(0).isChanged());
    }

    @Test
    void noWarningWithoutXmp(FxRobot robot) throws TimeoutException {
        TestFiles.image(dir, "c.jpg");

        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);

        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    private static TableView<MediaFile> table(FxRobot robot) {
        return robot.lookup("#mediaTable").queryTableView();
    }

    @Stop
    void stop() {
        manager.stop();
    }

    // a.jpg without coordinates, a.xmp of another program with coordinates
    private MediaFile loadFileWithXmp(FxRobot robot) throws TimeoutException {
        TestFiles.image(dir, "a.jpg");
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-XMP-exif:GPSLatitude#=46.5", "-XMP-exif:GPSLongitude#=11.5", "-o",
                    dir.resolve("a.xmp").toString()));
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
        // the lens run after loading shows its progress in the status line, too
        try {
            controller.lensRunIdle().get(60, TimeUnit.SECONDS);
        } catch (InterruptedException | ExecutionException ex) {
            throw new IllegalStateException(ex);
        }
        WaitForAsyncUtils.waitForFxEvents();
        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
        return table.getItems().get(0);
    }

    @Test
    void xmpValuesArePendingAsOneUndoStep(FxRobot robot) throws TimeoutException {
        final MediaFile file = loadFileWithXmp(robot);

        assertEquals(46.5, file.latitude(), 1e-6);
        assertTrue(file.isChanged());
        assertEquals("Save (1)", robot.lookup("#saveButton").queryButton().getText());
        assertEquals("1 files got values from their .xmp - save to write them into the files",
                robot.lookup("#statusLabel").queryAs(Label.class).getText());

        robot.interact(() -> robot.lookup("#undoButton").queryButton().fire());
        assertNull(file.latitude());
        assertFalse(file.isChanged());
    }

    @Test
    void savingWritesTheXmpValuesIntoTheFile(FxRobot robot) throws TimeoutException {
        final MediaFile file = loadFileWithXmp(robot);

        robot.interact(() -> robot.lookup("#saveButton").queryButton().fire());
        UiTestSupport.waitUntilIdle(controller);
        WaitForAsyncUtils.waitForFxEvents();

        try (ExifTool tool = new ExifTool(exifTool)) {
            final Map<String, Object> tags = tool.readJson(List.of(file.path()), List.of("Composite:GPSLatitude")).get(0);
            assertEquals(46.5, ((Number) tags.get("Composite:GPSLatitude")).doubleValue(), 1e-6);
        }
        assertFalse(file.isChanged());
        assertEquals(46.5, file.latitude(), 1e-6);
    }
}
