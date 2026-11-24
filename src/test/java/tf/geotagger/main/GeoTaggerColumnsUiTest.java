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

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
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

/**
 * UI tests of the optional columns of the file list (plan 10): camera, exposure, file and image.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerColumnsUiTest {
    static final List<String> INFO_COLUMNS = List.of("makeColumn", "modelColumn", "lensColumn", "apertureColumn",
            "exposureTimeColumn", "isoColumn", "focalLengthColumn", "focalLength35Column", "fileSizeColumn",
            "fileDateColumn", "imageSizeColumn", "ratingColumn");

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

    // one image per list of ExifTool arguments: a.jpg, b.jpg, ...
    @SafeVarargs
    private void loadImages(FxRobot robot, List<String>... tags) throws TimeoutException {
        try (ExifTool tool = new ExifTool(exifTool)) {
            for (int i = 0; i < tags.length; i++) {
                final Path file = TestFiles.image(dir, (char) ('a' + i) + ".jpg");
                if (!tags[i].isEmpty()) {
                    final List<String> arguments = new ArrayList<>(List.of("-overwrite_original"));
                    arguments.addAll(tags[i]);
                    arguments.add(file.toString());
                    tool.execute(arguments);
                }
            }
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);
    }

    private static TableView<MediaFile> table(FxRobot robot) {
        return robot.lookup("#mediaTable").queryTableView();
    }

    private static TableColumn<MediaFile, ?> column(FxRobot robot, String id) {
        return table(robot).getColumns().stream().filter(column -> id.equals(column.getId())).findFirst()
                .orElseThrow(() -> new AssertionError("No column " + id));
    }

    private static MediaFile fileNamed(FxRobot robot, String name) {
        return table(robot).getItems().stream().filter(file -> file.path().getFileName().toString().equals(name))
                .findFirst().orElseThrow();
    }

    private static List<String> namesSortedBy(FxRobot robot, String id) {
        final TableView<MediaFile> table = table(robot);
        final TableColumn<MediaFile, ?> column = column(robot, id);
        robot.interact(() -> {
            column.setSortType(TableColumn.SortType.ASCENDING);
            table.getSortOrder().setAll(List.of(column));
        });
        WaitForAsyncUtils.waitForFxEvents();
        return table.getItems().stream().map(file -> file.path().getFileName().toString()).toList();
    }

    @Test
    void infoColumnsAreHiddenAtFirst(FxRobot robot) {
        assertEquals(22, table(robot).getColumns().size());
        for (String id : INFO_COLUMNS) {
            assertFalse(column(robot, id).isVisible(), id);
        }
    }

    @Test
    void infoColumnsShowTheValues(FxRobot robot) throws TimeoutException {
        loadImages(robot, List.of("-IFD0:Make=Canon", "-IFD0:Model=Canon EOS 70D", "-ExifIFD:FNumber#=7.1",
                "-ExifIFD:ExposureTime#=0.0003125", "-ExifIFD:ISO#=1600", "-ExifIFD:FocalLength#=50", "-XMP-xmp:Rating=4"));
        final MediaFile file = fileNamed(robot, "a.jpg");

        assertEquals("Canon", InfoColumns.text("makeColumn", file));
        assertEquals("Canon EOS 70D", InfoColumns.text("modelColumn", file));
        assertEquals("f/7.1", InfoColumns.text("apertureColumn", file));
        assertEquals("1/3200 s", InfoColumns.text("exposureTimeColumn", file));
        assertEquals("1600", InfoColumns.text("isoColumn", file));
        assertEquals("50 mm", InfoColumns.text("focalLengthColumn", file));
        assertEquals("★★★★", InfoColumns.text("ratingColumn", file));
    }

    @Test
    void columnsSortByValue(FxRobot robot) throws TimeoutException {
        // plan 10: as text 1600 would come before 200 and 1/3200 after 1/60 - empty cells first
        loadImages(robot, List.of("-ExifIFD:ISO#=200", "-ExifIFD:ExposureTime#=0.0166667"),
                List.of("-ExifIFD:ISO#=1600", "-ExifIFD:ExposureTime#=0.0003125"), List.of());

        assertEquals(List.of("c.jpg", "a.jpg", "b.jpg"), namesSortedBy(robot, "isoColumn"));
        assertEquals(List.of("c.jpg", "b.jpg", "a.jpg"), namesSortedBy(robot, "exposureTimeColumn"));
    }

    @Test
    void fileSizeSortsByValue(FxRobot robot) throws TimeoutException {
        // plan 11: as text "21 KB" would come before "700 B" and "9 KB"
        loadImages(robot, List.of("-XMP-dc:Description=" + "x".repeat(8_000)),
                List.of("-XMP-dc:Description=" + "x".repeat(20_000)), List.of());

        assertEquals(List.of("c.jpg", "a.jpg", "b.jpg"), namesSortedBy(robot, "fileSizeColumn"));
    }

    @Test
    void imageSizeSortsByPixels(FxRobot robot) throws IOException, TimeoutException {
        // plan 11: as text "100 × 10" would come before "20 × 20" and "9 × 9"
        for (String[] image : new String[][] {{"a.jpg", "100", "10"}, {"b.jpg", "9", "9"}, {"c.jpg", "20", "20"}}) {
            ImageIO.write(new BufferedImage(Integer.parseInt(image[1]), Integer.parseInt(image[2]), BufferedImage.TYPE_INT_RGB),
                    "jpg", dir.resolve(image[0]).toFile());
        }
        robot.interact(() -> controller.loadFolder(dir, false));
        UiTestSupport.waitUntilIdle(controller);

        assertEquals(List.of("b.jpg", "c.jpg", "a.jpg"), namesSortedBy(robot, "imageSizeColumn"));
    }

    @Test
    void cellsShowTheText(FxRobot robot) throws TimeoutException {
        // plan 11: the cell factory itself, not only InfoColumns.text
        loadImages(robot, List.of("-ExifIFD:ISO#=1600"));
        robot.interact(() -> column(robot, "isoColumn").setVisible(true));
        WaitForAsyncUtils.waitForFxEvents();

        final List<String> texts = robot.lookup(".table-cell").queryAllAs(TableCell.class).stream()
                .filter(cell -> cell.getTableColumn() != null && "isoColumn".equals(cell.getTableColumn().getId()))
                .filter(cell -> cell.getIndex() == 0)
                .map(TableCell::getText).toList();
        assertEquals(List.of("1600"), texts);
    }

    @Test
    void unratedSortsWithTheEmptyCells(FxRobot robot) throws TimeoutException {
        // final review of plan 10: rating 0 (written by Lightroom and Windows) shows nothing - it belongs to the empty
        // cells at the start, not behind "Rejected"
        loadImages(robot, List.of("-XMP-xmp:Rating=0"), List.of("-XMP-xmp:Rating=-1"), List.of(), List.of("-XMP-xmp:Rating=3"));

        assertEquals(List.of("a.jpg", "c.jpg", "b.jpg", "d.jpg"), namesSortedBy(robot, "ratingColumn"));
    }
}
