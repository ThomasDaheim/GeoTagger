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
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.framework.junit5.Stop;
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.model.FileFilter;
import tf.geotagger.model.FileFilter.Change;
import tf.geotagger.model.FileFilter.Kind;
import tf.geotagger.model.FileFilter.Presence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The filter stored by the last session is active right after the start (plan 7).
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerFilterRestoreUiTest {
    private static Path exifTool;

    private GeoTaggerManager manager;

    @BeforeAll
    static void requireExifTool() {
        // without ExifTool GeoTagger would show a modal "ExifTool not found" - skip instead
        exifTool = ExifToolTestSupport.require();
    }

    @Start
    void start(Stage stage) throws IOException {
        UiTestSupport.preparePreferences(exifTool);
        // as left by the last session
        FilterSettings.store(new FileFilter(Presence.WITH, Presence.WITHOUT, Presence.ANY, Change.ANY, Kind.RAW));
        manager = UiTestSupport.start(stage);
    }

    @Stop
    void stop() {
        manager.stop();
    }

    @Test
    void storedFilterIsRestoredAtStart(FxRobot robot) {
        assertEquals("With coordinates (0)", robot.lookup("#filter-coordinates").queryButton().getText());
        assertEquals("Without place (0)", robot.lookup("#filter-place").queryButton().getText());
        assertEquals("RAW (0)", robot.lookup("#filter-kind").queryButton().getText());
        assertEquals("Altitude", robot.lookup("#filter-altitude").queryButton().getText());
        assertTrue(robot.lookup("#filter-kind").queryButton().getStyleClass().contains("filter-active"));
    }
}
