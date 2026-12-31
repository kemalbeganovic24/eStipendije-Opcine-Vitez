package org.example.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DatabaseExportTest {
    @Test
    void textIsQuotedAndEscaped() {
        assertEquals("'Ali\\'s'", DatabaseExport.quote("Ali's"));
        assertEquals("'a\\\\b'", DatabaseExport.quote("a\\b"));
        assertEquals("'red1\\nred2'", DatabaseExport.quote("red1\nred2"));
        assertEquals("'čćšđž'", DatabaseExport.quote("čćšđž"));
        assertEquals("'a\\0b\\Zc'", DatabaseExport.quote("a\0b\032c"));
    }

    @Test
    void identifiersAreBackticked() {
        assertEquals("`prijave`", DatabaseExport.identifier("prijave"));
        assertEquals("`a``b`", DatabaseExport.identifier("a`b"));
    }
}
