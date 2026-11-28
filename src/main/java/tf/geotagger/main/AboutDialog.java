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

import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import jfxtras.styles.jmetro.JMetro;
import jfxtras.styles.jmetro.Style;

/**
 * "About GeoTagger" (plan 13): icon, version, license, ExifTool, Java and JavaFX, links.
 */
final class AboutDialog {
    private AboutDialog() {
    }

    /**
     * Shows the window - it doesn't wait until it is closed.
     *
     * @param owner the main window
     * @param exifToolText e.g. "ExifTool 13.59 - C:\...\exiftool.exe" or "ExifTool not found"
     * @param openUrl opens a link in the browser
     * @return the window
     */
    static Stage show(Window owner, String exifToolText, Consumer<String> openUrl) {
        final Stage stage = new Stage();

        // the largest icon, scaled down - sharp also with 150 % or 200 % Windows scaling
        final ImageView icon = new ImageView(AppInfo.icons().isEmpty() ? null : AppInfo.icons().getLast());
        icon.setFitWidth(96);
        icon.setFitHeight(96);
        icon.setSmooth(true);
        final Label version = new Label(GeoTaggerManager.TITLE + " " + AppInfo.version());
        version.setId("aboutVersion");
        version.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        final Label description = new Label("Sets coordinates, place, altitude and time zone of photos and videos - "
                + "a replacement for the parts of GeoSetter that are still needed.");
        description.setWrapText(true);
        final Label copyright = new Label("Copyright (c) 2026 Thomas Feuster - BSD 3-Clause License");
        final Label exifTool = new Label(exifToolText);
        exifTool.setId("aboutExifTool");
        exifTool.setWrapText(true);
        final Label java = new Label("Java " + System.getProperty("java.version") + ", JavaFX "
                + System.getProperty("javafx.runtime.version", "?"));
        final HBox links = new HBox(12, link("GitHub", HelpLinks.GITHUB_URL, openUrl),
                link("Online help", HelpLinks.WIKI_URL, openUrl), link("ExifTool", HelpLinks.EXIFTOOL_URL, openUrl));
        links.setAlignment(Pos.CENTER_LEFT);

        final Button close = new Button("Close");
        close.setId("aboutClose");
        close.setDefaultButton(true);
        // Esc closes as well
        close.setCancelButton(true);
        close.setOnAction(event -> stage.close());
        final ButtonBar buttons = new ButtonBar();
        ButtonBar.setButtonData(close, ButtonBar.ButtonData.CANCEL_CLOSE);
        buttons.getButtons().add(close);

        final VBox text = new VBox(8, version, description, copyright, exifTool, java, links, buttons);
        text.setPrefWidth(420);
        final HBox content = new HBox(16, icon, text);
        content.setPadding(new Insets(16));

        final Scene scene = new Scene(content);
        // same look as the main window
        new JMetro(Style.LIGHT).setScene(scene);
        scene.getStylesheets().add(GeoTaggerManager.STYLESHEET);
        stage.setScene(scene);
        stage.setTitle("About " + GeoTaggerManager.TITLE);
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setResizable(false);
        AppInfo.setIcons(stage);
        stage.show();
        return stage;
    }

    private static Hyperlink link(String text, String url, Consumer<String> openUrl) {
        final Hyperlink link = new Hyperlink(text);
        link.setOnAction(event -> openUrl.accept(url));
        return link;
    }
}
