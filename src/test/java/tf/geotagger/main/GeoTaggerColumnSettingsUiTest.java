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
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.framework.junit5.Stop;
import org.testfx.util.WaitForAsyncUtils;
import tf.helper.general.NodePreferencesStore;
import tf.helper.javafx.TableViewPreferences;
import tf.geotagger.metadata.ExifToolTestSupport;
import tf.geotagger.model.MediaFile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UI test of the table settings saved before plan 10 - they must survive the new columns. A class of its own: the
 * settings must be in the store before the window starts.
 */
@Tag("UI")
@ExtendWith(ApplicationExtension.class)
class GeoTaggerColumnSettingsUiTest {
    private static final String PREFIX = "mediaTable2-";
    // the ten columns of the FXML - city and country swapped
    private static final List<String> OLD_ORDER = List.of("nameColumn", "captureTimeColumn", "coordinatesColumn",
            "altitudeColumn", "countryCodeColumn", "cityColumn", "stateColumn", "countryColumn", "sublocationColumn",
            "timeOffsetColumn");
    // the ten columns as the FXML has them
    private static final List<String> FXML_ORDER = List.of("nameColumn", "captureTimeColumn", "coordinatesColumn",
            "altitudeColumn", "countryCodeColumn", "countryColumn", "stateColumn", "cityColumn", "sublocationColumn",
            "timeOffsetColumn");

    private static Path exifTool;

    private GeoTaggerManager manager;

    @BeforeAll
    static void requireExifTool() {
        exifTool = ExifToolTestSupport.require();
    }

    @Start
    void start(Stage stage) throws IOException {
        UiTestSupport.preparePreferences(exifTool);
        final NodePreferencesStore store = GeoTaggerPreferences.store();
        for (int i = 0; i < OLD_ORDER.size(); i++) {
            store.put(PREFIX + "ColumnOrder-" + i, OLD_ORDER.get(i));
            store.put(PREFIX + "ColumnWidth-" + i, OLD_ORDER.get(i).equals("cityColumn") ? "111.0" : "90.0");
            store.put(PREFIX + "ColumnVisibility-" + i, String.valueOf(!OLD_ORDER.get(i).equals("timeOffsetColumn")));
        }
        manager = UiTestSupport.start(stage);
    }

    @Stop
    void stop() {
        manager.stop();
        // stop() saves the table again - the next test prepares fresh preferences anyway
        GeoTaggerPreferences.store().clear();
    }

    @Test
    void oldColumnSettingsSurvive(FxRobot robot) {
        final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
        final List<String> ids = table.getColumns().stream().map(TableColumn::getId).toList();

        assertEquals(OLD_ORDER, ids.subList(0, 10));
        assertEquals(GeoTaggerColumnsUiTest.INFO_COLUMNS, ids.subList(10, ids.size()));
        final TableColumn<MediaFile, ?> city = table.getColumns().get(5);
        assertEquals(111.0, city.getPrefWidth(), 0.1);
        assertFalse(table.getColumns().get(9).isVisible());
        assertTrue(table.getColumns().get(7).isVisible());
        table.getColumns().subList(10, ids.size()).forEach(column -> assertFalse(column.isVisible(), column.getId()));
    }

    @Test
    void shownInfoColumnSurvivesTheNextStart(FxRobot robot) {
        // after the first start the settings know all 22 columns - a column the user showed and moved stays so. The
        // next start gets a fresh table like the one of the FXML (restarting in the same stage upsets JMetro)
        final TableView<MediaFile> next = WaitForAsyncUtils.waitFor(WaitForAsyncUtils.asyncFx(() -> {
            final TableView<MediaFile> table = robot.lookup("#mediaTable").queryTableView();
            final TableColumn<MediaFile, ?> iso = table.getColumns().stream()
                    .filter(column -> "isoColumn".equals(column.getId())).findFirst().orElseThrow();
            iso.setVisible(true);
            iso.setPrefWidth(77);
            table.getColumns().remove(iso);
            table.getColumns().add(1, iso);
            // what closing GeoTagger saves
            TableViewPreferences.saveTableViewPreferences(table, "mediaTable2", GeoTaggerPreferences.store());

            final TableView<MediaFile> fresh = new TableView<>();
            for (String id : FXML_ORDER) {
                final TableColumn<MediaFile, String> column = new TableColumn<>(id);
                column.setId(id);
                fresh.getColumns().add(column);
            }
            GeoTagger.restoreColumns(fresh, InfoColumns.create(), GeoTaggerPreferences.store());
            return fresh;
        }));

        final TableColumn<MediaFile, ?> second = next.getColumns().get(1);
        assertEquals("isoColumn", second.getId());
        assertTrue(second.isVisible());
        assertEquals(77.0, second.getPrefWidth(), 0.1);
        assertEquals(22, next.getColumns().size());
        assertEquals("cityColumn", next.getColumns().get(6).getId());
        assertEquals(111.0, next.getColumns().get(6).getPrefWidth(), 0.1);
    }
}
