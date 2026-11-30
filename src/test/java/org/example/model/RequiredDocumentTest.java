
package org.example.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RequiredDocumentTest {

    @Test
    void noviDokumentImaIspravnePocetneVrijednosti() {

        RequiredDocument dokument = new RequiredDocument();

        assertTrue(dokument.isObavezan());
        assertEquals(OdnosiSeNa.STUDENT, dokument.getOdnosiSeNa());
        assertTrue(dokument.isAktivan());
    }
}
