package org.example.service;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class ApplicationImportFileTest {
    @TempDir Path folder;

    private Path template(String extension) throws Exception {
        String name = "prijave." + extension;
        try (var input = getClass().getResourceAsStream("/templates/" + name)) {
            var file = folder.resolve(name);
            Files.copy(input, file);
            return file;
        }
    }

    @Test
    void bothTemplatesPreserveDatesAccentsLeadingZerosAndDecimalAverages() throws Exception {
        var csv = ApplicationImportFile.read(template("csv"));
        assertEquals(csv, ApplicationImportFile.read(template("xlsx")));
        assertEquals(3, csv.size());
        assertEquals("0403004001017", csv.getFirst().jmbg());
        assertEquals(LocalDate.of(2004, 3, 4), csv.getFirst().birth());
        assertEquals("Testić", csv.getLast().lastName());
        assertEquals("9.45", csv.getFirst().studies().average().toPlainString());
    }

    @Test
    void csvSupportsQuotedFieldsBlankLinesAndLocalDates() throws Exception {
        var lines = Files.readAllLines(template("csv"));
        var row = lines.get(1).replace("9,45", "9.45").replace(';', ',')
                .replace("2004-03-04", "04.03.2004.").replace("Probna ulica 1", "\"Ulica, broj 1\"");
        var file = Files.writeString(folder.resolve("test.CSV"), lines.getFirst().replace(';', ',') + "\n\n" + row);
        var parsed = ApplicationImportFile.read(file).getFirst();
        assertEquals("Ulica, broj 1", parsed.contact().address());
        assertEquals(3, parsed.row());
    }

    @Test
    void legacyExcelReadsCellsButDoesNotExecuteFormulas() throws Exception {
        var path = folder.resolve("test.xls");
        var lines = Files.readAllLines(template("csv"));
        try (var book = new HSSFWorkbook()) {
            var sheet = book.createSheet();
            for (int r = 0; r < 2; r++) {
                var row = sheet.createRow(r);
                String[] values = lines.get(r).replace("\uFEFF", "").split(";");
                for (int col = 0; col < values.length; col++) row.createCell(col).setCellValue(values[col]);
            }
            sheet.getRow(1).getCell(2).setCellValue(403004001017d);
            try (var out = Files.newOutputStream(path)) {
                book.write(out);
            }
            assertEquals("0403004001017", ApplicationImportFile.read(path).getFirst().jmbg());
            sheet.getRow(1).getCell(16).setCellFormula("4+5");
            try (var out = Files.newOutputStream(path)) {
                book.write(out);
            }
            var error = assertThrows(IllegalArgumentException.class, () -> ApplicationImportFile.read(path));
            assertTrue(error.getMessage().contains("Red 2"));
        }
    }

    @Test
    void rejectsInvalidOrDuplicateRowsWithRowNumberButWithoutPersonalData() throws Exception {
        var lines = Files.readAllLines(template("csv"));
        var row = lines.get(1);
        for (var bad : new String[]{row, row.replace("0403004001017", "0403004001011"),
                lines.get(2).replace("9,20", "11"), lines.get(2).replace("test.adnan47", "test.ena47"),
                lines.get(2).replace("adnan47@", "ena47@"), lines.get(2).replace("2003-07-17", "31.02.2003")}) {
            var file = Files.writeString(folder.resolve("test.csv"), lines.getFirst() + "\n" + row + "\n" + bad);
            var error = assertThrows(IllegalArgumentException.class, () -> ApplicationImportFile.read(file));
            assertTrue(error.getMessage().contains("Red 3"));
            assertFalse(error.getMessage().contains("0403004"));
        }
    }

    @Test
    void invalidHeaderEmptyFileOversizedFileAndUnsupportedFormatFail() throws Exception {
        var lines = Files.readAllLines(template("csv"));
        var file = folder.resolve("bad.csv");
        for (var text : new String[]{"", lines.getFirst(), lines.getFirst().replace("JMBG", "Lozinka") + "\n" + lines.get(1),
                "x".repeat(5 * 1024 * 1024 + 1)}) {
            Files.writeString(file, text);
            assertThrows(IllegalArgumentException.class, () -> ApplicationImportFile.read(file));
        }
        assertThrows(IllegalArgumentException.class, () -> ApplicationImportFile.read(folder.resolve("bad.pdf")));
        var broken = Files.writeString(folder.resolve("bad.xlsx"), "Test");
        assertThrows(IllegalArgumentException.class, () -> ApplicationImportFile.read(broken));
    }
}
