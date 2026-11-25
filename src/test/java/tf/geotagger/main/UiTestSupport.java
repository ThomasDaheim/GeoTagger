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
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Assumptions;
import org.testfx.api.FxRobot;
import org.testfx.util.WaitForAsyncUtils;
import tf.geotagger.model.Field;

/**
 * Helpers for the UI tests of GeoTagger - see docs/superpowers/plans/2026-11-05-plan-ui-test-geruest.md.
 */
final class UiTestSupport {
    // preferences node of the tests - set by the Gradle test tasks in build.gradle
    private static final String TEST_NODE = "tf/geotagger/test";

    static {
        // uiTest without screen (plan 11b): test JVMs running at the same time need their own preferences - set before
        // GeoTaggerPreferences reads the node
        if (Boolean.getBoolean("geotagger.preferences.perWorker") && TEST_NODE.equals(System.getProperty("geotagger.preferences"))) {
            System.setProperty("geotagger.preferences", TEST_NODE + "/worker" + System.getProperty("org.gradle.test.worker", "0"));
        }
    }

    private UiTestSupport() {
    }

    /**
     * Fresh preferences for each test - in the test node set by the Gradle test tasks, never the real one.
     *
     * @param exifTool ExifTool executable GeoTagger shall use
     * @throws org.opentest4j.TestAbortedException if the test node isn't set - the test is skipped then
     */
    static void preparePreferences(Path exifTool) {
        // started without the Gradle test tasks (e.g. another IDE runner) clear() would wipe the real settings
        Assumptions.assumeTrue(String.valueOf(System.getProperty("geotagger.preferences")).startsWith(TEST_NODE),
                "UI tests need -Dgeotagger.preferences=" + TEST_NODE + " - run them via Gradle");
        GeoTaggerPreferences.store().clear();
        // the recent GPX files have a node of their own (plan 12)
        try {
            Preferences.userRoot().node(System.getProperty("geotagger.preferences")).node(GeoTaggerPreferences.RECENT_GPX_NODE).clear();
        } catch (BackingStoreException ex) {
            throw new IllegalStateException(ex);
        }
        GeoTaggerPreferences.EXIFTOOL_PATH.put(exifTool.toString());
    }

    /**
     * Starts GeoTagger in the stage of TestFX - must be called on the JavaFX thread, e.g. from {@code @Start}.
     *
     * @param stage stage provided by TestFX
     * @return the started application - call stop() in {@code @Stop}
     * @throws IOException if the main window can't be loaded
     */
    static GeoTaggerManager start(Stage stage) throws IOException {
        // TestFX reuses the stage for all tests - a dialog left open by the previous test (e.g. a Cancel click that
        // didn't land) would be modal for this stage and swallow the keys of this test
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window != stage && window instanceof Stage dialog) {
                dialog.close();
            }
        }
        final GeoTaggerManager manager = new GeoTaggerManager();
        manager.start(stage);
        // the robot clicks screen positions - the window must stay in front while the test runs
        stage.setAlwaysOnTop(true);
        return manager;
    }

    /**
     * Waits until a folder is loaded and all resulting updates of the window are done.
     *
     * @param controller controller of the main window
     * @throws TimeoutException if loading takes more than 30 seconds
     */
    static void waitUntilIdle(GeoTagger controller) throws TimeoutException {
        WaitForAsyncUtils.waitFor(30, TimeUnit.SECONDS, () -> !controller.isBusy());
        // the result is shown in an event handler on the JavaFX thread - wait until it has run
        WaitForAsyncUtils.waitForFxEvents();
        // plan 11: after loading the lens names are read in the background - at its end the table is refreshed and
        // its rows are new; a test must not click a row of before
        try {
            controller.lensRunIdle().get(60, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        } catch (ExecutionException ex) {
            throw new IllegalStateException(ex);
        }
        WaitForAsyncUtils.waitForFxEvents();
    }

    /**
     * Waits until the map page is loaded - markers and tracks given before are shown then.
     *
     * @param controller controller of the main window
     * @throws TimeoutException if the map isn't ready within 30 seconds
     */
    static void waitUntilMapReady(GeoTagger controller) throws TimeoutException {
        WaitForAsyncUtils.waitFor(30, TimeUnit.SECONDS, () -> controller.mapPane().isReady());
        WaitForAsyncUtils.waitForFxEvents();
    }

    /**
     * Opens the edit dialog for the selected files with ctrl+e, like a user.
     *
     * @param robot robot of the test
     * @throws TimeoutException if the dialog doesn't show up within 5 seconds
     */
    static void openEditDialog(FxRobot robot) throws TimeoutException {
        // keys go to the focused window - the first test of a run starts without the focus; a click on the status
        // bar changes nothing else
        final Node status = robot.lookup("#statusLabel").query();
        robot.clickOn(status);
        if (!status.getScene().getWindow().isFocused()) {
            robot.interact(() -> status.getScene().getWindow().requestFocus());
        }
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> status.getScene().getWindow().isFocused());
        robot.push(KeyCode.CONTROL, KeyCode.E);
        waitForEditDialog(robot);
    }

    /**
     * Waits until the edit dialog is shown.
     *
     * @param robot robot of the test
     * @throws TimeoutException if the dialog doesn't show up within 5 seconds
     */
    static void waitForEditDialog(FxRobot robot) throws TimeoutException {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#editOk").tryQuery().map(Node::isVisible).orElse(false));
        WaitForAsyncUtils.waitForFxEvents();
    }

    /**
     * @param robot robot of the test
     * @param field a field
     * @return its text field in the open edit dialog
     */
    static TextField editField(FxRobot robot, Field field) {
        return robot.lookup("#details-" + field.name()).queryAs(TextField.class);
    }

    /**
     * Replaces the text of a field in the open edit dialog, like a user.
     *
     * @param robot robot of the test
     * @param field field to change
     * @param text new text
     */
    static void typeInto(FxRobot robot, Field field, String text) {
        final TextField input = editField(robot, field);
        robot.clickOn(input);
        // the keys must go to this field - right after the dialog opened the click sometimes only activates the window
        if (!input.isFocused()) {
            robot.interact(input::requestFocus);
        }
        try {
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, input::isFocused);
        } catch (TimeoutException ex) {
            throw new IllegalStateException(field + " didn't get the focus", ex);
        }
        robot.interact(input::selectAll);
        robot.write(text);
        WaitForAsyncUtils.waitForFxEvents();
    }

    /**
     * Opens the edit dialog for the selected files with the button "Edit..." - without mouse or keyboard, a click lost
     * while the PC is in use can't happen (plan 11b). Only tests of the shortcut use openEditDialog().
     *
     * @param robot robot of the test
     * @throws TimeoutException if the dialog doesn't show up within 5 seconds
     */
    static void openEditDialogWithButton(FxRobot robot) throws TimeoutException {
        final Button edit = robot.lookup("#editButton").queryButton();
        // the dialog is modal - firing mustn't wait for it to close
        WaitForAsyncUtils.asyncFx(edit::fire);
        waitForEditDialog(robot);
    }

    /**
     * Replaces the text of a field in the open edit dialog without typing - for tests that don't test typing itself.
     *
     * @param robot robot of the test
     * @param field field to change
     * @param text new text
     */
    static void setField(FxRobot robot, Field field, String text) {
        robot.interact(() -> editField(robot, field).setText(text));
    }

    /**
     * Fires a button, check box or toggle of the window or a dialog, e.g. "#editOk" or "#undoButton" - no mouse click
     * (plan 11b). Fired asynchronously: a modal dialog it opens doesn't block the test.
     *
     * @param robot robot of the test
     * @param id CSS id of the button, e.g. "#editCancel"
     */
    static void fireButton(FxRobot robot, String id) {
        final ButtonBase button = robot.lookup(id).queryAs(ButtonBase.class);
        WaitForAsyncUtils.asyncFx(button::fire);
        WaitForAsyncUtils.waitForFxEvents();
    }

    /**
     * Changes fields of the selected files in the edit dialog and confirms with OK - with "Edit...", setText and OK
     * fired; tests of typing type themselves (plan 11b).
     *
     * @param robot robot of the test
     * @param values new text per field
     * @throws TimeoutException if the dialog doesn't show up within 5 seconds
     */
    static void edit(FxRobot robot, Map<Field, String> values) throws TimeoutException {
        openEditDialogWithButton(robot);
        values.forEach((field, text) -> setField(robot, field, text));
        fireButton(robot, "#editOk");
    }
}
