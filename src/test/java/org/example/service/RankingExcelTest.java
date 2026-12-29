package org.example.service;

import org.example.dao.RankingDao.Row;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RankingExcelTest {
    @Test
    void writesWorkbookWithRowsAndEscapedText(@TempDir Path folder) throws Exception {
        var rows = List.of(new Row(1, "Amar", "Ogledić", new BigDecimal("51.50"), new BigDecimal("9.10"),
                new BigDecimal("300.00"), 2, "OSTVARIO", "VISI_PROSJEK", "STIP-1", "Fakultet <A> & B"));
        Path file = folder.resolve("lista.xlsx");
        RankingExcel.write(file, "PRELIMINARNA LISTA", "01-1-34", List.of("Kategorija: C"), rows);
        try (ZipFile zip = new ZipFile(file.toFile())) {
            assertTrue(zip.getEntry("xl/worksheets/sheet1.xml") != null);
            String sheet = new String(zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).readAllBytes(),
                    StandardCharsets.UTF_8);
            assertTrue(sheet.contains("Ogledić Amar"));
            assertTrue(sheet.contains("Fakultet &lt;A&gt; &amp; B"));
            assertTrue(sheet.contains("<v>51.50</v>"));
            assertTrue(sheet.contains("Broj: 01-1-34"));
        }
    }

    @Test
    void escapesMarkupAndDropsControlCharacters() {
        assertEquals("a &amp; &lt;b&gt; &quot;c&quot;", RankingExcel.escape("a & <b> \"c\""));
        assertEquals("ab", RankingExcel.escape("a\u0001b"));
    }
}
