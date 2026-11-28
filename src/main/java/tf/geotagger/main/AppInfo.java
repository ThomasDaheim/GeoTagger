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
import java.io.InputStream;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import javafx.scene.image.Image;
import javafx.stage.Stage;

/**
 * Version and icon of GeoTagger (plan 13).
 */
final class AppInfo {
    private static final String UNKNOWN = "unknown";
    private static final List<Integer> ICON_SIZES = List.of(16, 24, 32, 48, 64, 128, 256);
    private static List<Image> icons;

    private AppInfo() {
    }

    /**
     * @return the version of the build, e.g. "1.0" - "unknown" if the resource is missing or wasn't filled
     */
    static String version() {
        final Properties properties = new Properties();
        try (InputStream in = AppInfo.class.getResourceAsStream("/geotagger.properties")) {
            if (in != null) {
                properties.load(in);
            }
        } catch (IOException ex) {
            // no version - "unknown"
        }
        return version(properties);
    }

    /**
     * @param properties the content of geotagger.properties
     * @return its version - "unknown" without a version or with the placeholder that processResources replaces
     */
    static String version(Properties properties) {
        final String version = properties.getProperty("version", "").trim();
        return version.isEmpty() || version.contains("${") ? UNKNOWN : version;
    }

    /**
     * @return the icon in all sizes, the smallest first - loaded once
     */
    static synchronized List<Image> icons() {
        if (icons == null) {
            icons = ICON_SIZES.stream()
                    .flatMap(size -> {
                        final InputStream in = AppInfo.class.getResourceAsStream("/icon/GeoTagger-" + size + ".png");
                        return in == null ? Stream.empty() : Stream.of(new Image(in));
                    })
                    .toList();
        }
        return icons;
    }

    /**
     * @param stage gets the GeoTagger icon in the title bar and the task bar
     */
    static void setIcons(Stage stage) {
        stage.getIcons().setAll(icons());
    }
}
