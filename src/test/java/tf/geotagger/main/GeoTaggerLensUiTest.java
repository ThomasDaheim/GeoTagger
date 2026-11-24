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
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * UI tests of the lens names read from the maker notes after loading (plan 11) - with a copy of the private Canon
 * sample whose EXIF lens is deleted.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerLensUiTest {
    private static final Path SAMPLE = Path.of("src/test/resources/samples/IMG_6046.CR2");
    private static final String TAMRON = "TAMRON 18-400mm F/3.5-6.3 Di II VC HLD B028";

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

    // a folder with a copy of the Canon sample without lens in EXIF
    private Path canonWithoutExifLens() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(SAMPLE), "private sample files are not in the repo");
        final Path folder = Files.createDirectories(dir.resolve("canon"));
        final Path copy = Files.copy(SAMPLE, folder.resolve("copy.CR2"));
        try (ExifTool tool = new ExifTool(exifTool)) {
            tool.execute(List.of("-overwrite_original", "-ExifIFD:LensModel=", copy.toString()));
        }
        return folder;
    }

    private static TableView<MediaFile> table(FxRobot robot) {
        return robot.lookup("#mediaTable").queryTableView();
    }

    private static String status(FxRobot robot) {
        return robot.lookup("#statusLabel").queryAs(Label.class).getText();
    }

    private void waitForTheLensRun() throws InterruptedException, ExecutionException, TimeoutException {
        controller.lensRunIdle().get(60, TimeUnit.SECONDS);
        WaitForAsyncUtils.waitForFxEvents();
    }

    @Test
    void lensIsFilledInTheBackground(FxRobot robot) throws Exception {
        final Path folder = canonWithoutExifLens();

        robot.interact(() -> controller.loadFolder(folder, false));
        UiTestSupport.waitUntilIdle(controller);
        waitForTheLensRun();

        assertEquals(TAMRON, InfoColumns.text("lensColumn", table(robot).getItems().get(0)));
        assertEquals("Lens names read: 1 of 1 files", status(robot));
    }

    @Test
    void folderChangeDropsTheLensRun(FxRobot robot) throws Exception {
        final Path canon = canonWithoutExifLens();
        final Path other = Files.createDirectories(dir.resolve("other"));
        TestFiles.image(other, "a.jpg");
        TestFiles.image(other, "b.jpg");

        robot.interact(() -> controller.loadFolder(canon, false));
        UiTestSupport.waitUntilIdle(controller);
        robot.interact(() -> controller.loadFolder(other, false));
        UiTestSupport.waitUntilIdle(controller);
        waitForTheLensRun();

        table(robot).getItems().forEach(file -> assertNull(file.info().lens(), file.toString()));
        assertNotEquals("Lens names read: 1 of 1 files", status(robot));
    }
}
