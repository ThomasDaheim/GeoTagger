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
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HelpLinksTest {
    @Test
    void withoutBrowserTheUrlIsShown() {
        // final review of plan 13: JavaFX's HostServices swallow every error - the browser call itself has to report
        // that it failed, then the user gets the address instead of nothing
        final List<String> messages = new ArrayList<>();

        HelpLinks.open(uri -> {
            throw new IOException("no browser");
        }, HelpLinks.WIKI_URL, messages::add);

        assertEquals(1, messages.size());
        assertTrue(messages.get(0).contains(HelpLinks.WIKI_URL), messages.get(0));
    }

    @Test
    void browserGetsTheUrl() {
        final List<URI> browsed = new ArrayList<>();
        final List<String> messages = new ArrayList<>();

        HelpLinks.open(browsed::add, HelpLinks.WIKI_URL, messages::add);

        assertEquals(List.of(URI.create(HelpLinks.WIKI_URL)), browsed);
        assertTrue(messages.isEmpty());
    }

    @Test
    void linksPointToGitHub() {
        assertEquals("https://github.com/ThomasDaheim/GeoTagger/wiki", HelpLinks.WIKI_URL);
        assertEquals("https://github.com/ThomasDaheim/GeoTagger", HelpLinks.GITHUB_URL);
        assertEquals("https://exiftool.org", HelpLinks.EXIFTOOL_URL);
    }
}
