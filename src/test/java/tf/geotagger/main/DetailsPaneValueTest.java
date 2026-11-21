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

import org.junit.jupiter.api.Test;
import tf.geotagger.model.Field;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * When a text in the edit dialog counts as unchanged - without UI.
 */
class DetailsPaneValueTest {
    @Test
    void sameNumberInAnotherForm() {
        // plan 8: "46,5" for a shown "46.5" was a change - an empty undo step
        assertTrue(DetailsPane.sameValue(Field.LATITUDE, "46,5", "46.5"));
        assertTrue(DetailsPane.sameValue(Field.ALTITUDE, "1200.0", "1200"));
        assertTrue(DetailsPane.sameValue(Field.CITY, " Meran ", "Meran"));
    }

    @Test
    void differentNumber() {
        assertFalse(DetailsPane.sameValue(Field.LATITUDE, "46,51", "46.5"));
        assertFalse(DetailsPane.sameValue(Field.ALTITUDE, "", "1200"));
    }

    @Test
    void textIsComparedAsTyped() {
        // final review of plan 8: "IT" over a stored "it" is a correction - parsing upper-cases both
        assertFalse(DetailsPane.sameValue(Field.COUNTRY_CODE, "IT", "it"));
    }

    @Test
    void differentStaysText() {
        // a field showing "(different)" is empty - only a text typed in is a change; unparsable text is compared as text
        assertTrue(DetailsPane.sameValue(Field.LATITUDE, " ", ""));
        assertFalse(DetailsPane.sameValue(Field.LATITUDE, "(different)", ""));
        assertFalse(DetailsPane.sameValue(Field.LATITUDE, "46.5x", "46.5"));
    }
}
