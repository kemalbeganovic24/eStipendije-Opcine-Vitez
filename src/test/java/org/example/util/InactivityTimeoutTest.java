package org.example.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InactivityTimeoutTest {

    @Test
    void missingOrBlankUsesDefault() {
        assertEquals(15, InactivityTimeout.minutes(null));
        assertEquals(15, InactivityTimeout.minutes("  "));
    }

    @Test
    void validValueIsUsed() {
        assertEquals(30, InactivityTimeout.minutes(" 30 "));
        assertEquals(1, InactivityTimeout.minutes("1"));
        assertEquals(480, InactivityTimeout.minutes("480"));
    }

    @Test
    void invalidValueUsesDefault() {
        assertEquals(15, InactivityTimeout.minutes("abc"));
        assertEquals(15, InactivityTimeout.minutes("0"));
        assertEquals(15, InactivityTimeout.minutes("-5"));
        assertEquals(15, InactivityTimeout.minutes("481"));
    }
}
