
package org.example.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KonkursTest {

    @Test
    void noviKonkursImaStatusNacrt() {
        Konkurs konkurs = new Konkurs();

        assertEquals(StatusKonkursa.NACRT, konkurs.getStatus());
        assertNull(konkurs.getId());
    }

    @Test
    void statusKonkursaSeMozePromijeniti() {
        Konkurs konkurs = new Konkurs();

        konkurs.setStatus(StatusKonkursa.OTVOREN);

        assertEquals(StatusKonkursa.OTVOREN, konkurs.getStatus());
    }
}
