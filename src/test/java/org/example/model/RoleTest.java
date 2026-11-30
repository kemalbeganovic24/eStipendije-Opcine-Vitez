package org.example.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RoleTest {

    @Test
    void sifreIzBazeSeMapirajuNaUloge() {
        assertEquals(Role.ADMIN, Role.fromSifra("ADMIN"));
        assertEquals(Role.KOMISIJA, Role.fromSifra("KOMISIJA"));
        assertEquals(Role.STUDENT, Role.fromSifra("student"));
    }

    @Test
    void nepoznataSifraBacaGresku() {
        assertThrows(IllegalArgumentException.class, () -> Role.fromSifra("USER"));
        assertThrows(IllegalArgumentException.class, () -> Role.fromSifra(null));
    }

    @Test
    void postojeTacnoTriUloge() {
        assertEquals(3, Role.values().length);
    }
}
