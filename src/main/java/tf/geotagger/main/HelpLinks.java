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

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Web pages of the help button (plan 13) and how they are opened.
 */
final class HelpLinks {
    /** online help: the wiki on GitHub, like GPXEditor's */
    static final String WIKI_URL = "https://github.com/ThomasDaheim/GeoTagger/wiki";
    /** the project on GitHub */
    static final String GITHUB_URL = "https://github.com/ThomasDaheim/GeoTagger";
    /** ExifTool, which reads and writes all metadata */
    static final String EXIFTOOL_URL = "https://exiftool.org";

    private static final Logger LOGGER = Logger.getLogger(HelpLinks.class.getName());

    /**
     * Opens a page in a browser - and says so if it can't.
     */
    @FunctionalInterface
    interface Browser {
        /**
         * @param uri the page
         * @throws IOException if no browser can show it
         */
        void browse(URI uri) throws IOException;
    }

    /**
     * The default browser of the system. Not JavaFX's HostServices: they swallow every error, nobody would learn that
     * nothing opened (final review of plan 13).
     */
    static final Browser DESKTOP = uri -> {
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            throw new IOException("No browser available");
        }
        Desktop.getDesktop().browse(uri);
    };

    private HelpLinks() {
    }

    /**
     * Opens a page in a browser.
     *
     * @param browser opens the page
     * @param url the page
     * @param message shows a text to the user - gets the address if the page can't be opened
     */
    static void open(Browser browser, String url, Consumer<String> message) {
        try {
            browser.browse(URI.create(url));
        } catch (IOException | RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Can't open " + url, ex);
            message.accept("Please open " + url + " in your browser.");
        }
    }
}
