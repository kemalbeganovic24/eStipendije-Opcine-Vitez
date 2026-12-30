package org.example.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.example.dao.ContractViewDao.RenderData;
import org.example.dao.RankingDao.Row;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class PdfGenerationTest {
    @TempDir Path directory;

    @ParameterizedTest
    @CsvSource({
            "OSTVARIO, VISI_PROSJEK, Ostvario, Viši prosjek",
            "ISPOD_CRTE, NIZI_PRIHOD_PO_CLANU, Ispod crte, Niži prihod po članu",
            "OSTVARIO, VISA_GODINA_STUDIJA, Ostvario, Viša godina studija",
            "ISPOD_CRTE, RANIJE_VRIJEME_PRIJAVE, Ispod crte, Ranija prijava"
    })
    void rankingShowsCandidateScoresStatusAndTieBreaker(String status, String rule, String result, String note)
            throws IOException {
        var row = new Row(1, "Đana", "Šehić", new BigDecimal("96.75"), new BigDecimal("9.25"),
                new BigDecimal("214.30"), 3, status, rule, "P-21", "Pravni fakultet");
        var file = directory.resolve("rang.pdf");
        RankingPdf.write(file, "KONAČNA LISTA STIPENDISTA", " 01-158/26 ",
                List.of("Kategorija: Uspjeh", "Akademska godina 2026/2027"), List.of(row));
        try (var pdf = Loader.loadPDF(file.toFile())) {
            assertEquals(1, pdf.getNumberOfPages());
            String text = pageText(pdf, 1);
            assertTrue(text.contains("OPĆINA VITEZ"));
            assertTrue(text.contains("Broj: 01-158/26"));
            assertTrue(text.contains("PREDMET: KONAČNA LISTA STIPENDISTA"));
            assertTrue(text.contains("Kategorija: Uspjeh Akademska godina 2026/2027"));
            assertTrue(text.contains("Ukupan broj bodova"));
            assertTrue(text.endsWith("1 Šehić Đana 9,25 3 PRAVNI FAKULTET 214,30 96,75 " + result + " " + note), text);
        }
    }

    @Test
    void emptyRankingStillHasOnePageAndColumnHeadings() throws IOException {
        var file = directory.resolve("prazna.pdf");
        RankingPdf.write(file, "PRELIMINARNA LISTA", " ", List.of(), List.of());
        try (var pdf = Loader.loadPDF(file.toFile())) {
            assertEquals(1, pdf.getNumberOfPages());
            String text = pageText(pdf, 1);
            assertTrue(text.contains("PRELIMINARNA LISTA"));
            assertFalse(text.contains("Broj:"));
            assertTrue(text.contains("R/br. Prezime i ime Prosjek"));
            assertTrue(text.endsWith("Status Napomena (izjednačenje)"));
        }
    }

    @Test
    void missingOptionalDataHasReadablePlaceholders() throws IOException {
        var row = new Row(2, "Željko", "Čolić", null, null, null, null, "ODBIJEN", null, null, null);
        var file = directory.resolve("odbijen.pdf");
        RankingPdf.write(file, "Rang-lista", null, List.of(), List.of(row));
        try (var pdf = Loader.loadPDF(file.toFile())) {
            String text = pageText(pdf, 1);
            assertFalse(text.contains("null"));
            assertTrue(text.endsWith("2 Čolić Željko — — — Odbijen"), text);
        }
    }

    @Test
    void longDocumentNumberAndSubjectDoNotLoseTextBeforeTable() throws IOException {
        String number = "01-158-" + "12345678/".repeat(20) + "26";
        String title = "Preliminarna lista za " + "studente deficitarnih zanimanja ".repeat(6) + "u Vitezu";
        var file = directory.resolve("zaglavlje.pdf");
        RankingPdf.write(file, title, number, List.of("Kategorija: Tehnika"), List.of());
        try (var pdf = Loader.loadPDF(file.toFile())) {
            String text = pageText(pdf, 1);
            assertTrue(text.replace(" ", "").contains("Broj:" + number));
            assertTrue(text.contains("PREDMET: " + title + " Kategorija: Tehnika R/br."));
        }
    }

    @Test
    void longCompetitionNameWrapsAndWideTableCellsAreShortened() throws IOException {
        String competition = "Konkurs: " + "Stipendije za nadarene studente općine Vitez ".repeat(5) + "2026/27";
        var row = new Row(1, "Šejla", "Čengić-".repeat(12), new BigDecimal("81.50"), null, null, 2,
                "OSTVARIO", null, null, "Fakultet " + "društvenih nauka ".repeat(8));
        var file = directory.resolve("dugi-nazivi.pdf");
        RankingPdf.write(file, "Rang-lista", null, List.of(competition), List.of(row));
        try (var pdf = Loader.loadPDF(file.toFile())) {
            String text = pageText(pdf, 1);
            assertTrue(text.contains(competition));
            assertTrue(text.matches(".*1 Čengić-.*… — 2 FAKULTET .*… — 81,50 Ostvario"), text);
        }
    }

    @Test
    void rankingRepeatsTableHeadingsAndPreservesEveryRowInOrder() throws IOException {
        var rows = IntStream.rangeClosed(1, 85).mapToObj(i -> new Row(i, "Ema", "Kandidat-" + i,
                BigDecimal.valueOf(100 - i), null, null, 2, "OSTVARIO", null, null, "Pravo")).toList();
        var file = directory.resolve("svi.pdf");
        RankingPdf.write(file, "Konačna lista", null, List.of(), rows);
        try (var pdf = Loader.loadPDF(file.toFile())) {
            assertTrue(pdf.getNumberOfPages() >= 3);
            var candidates = Pattern.compile("\\d+ Kandidat-\\d+ Ema — 2 PRAVO — \\d+ Ostvario");
            var actual = new ArrayList<String>();
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                String text = pageText(pdf, page);
                assertTrue(text.contains("R/br. Prezime i ime"));
                assertEquals(page == 1, text.contains("OPĆINA VITEZ"));
                var entries = candidates.matcher(text).results().map(match -> match.group()).toList();
                assertFalse(entries.isEmpty(), text);
                actual.addAll(entries);
            }
            assertEquals(rows.stream().map(row -> row.position() + " " + row.lastName()
                    + " Ema — 2 PRAVO — " + row.total() + " Ostvario").toList(), actual);
        }
    }

    @Test
    void contractFromDefaultTemplateContainsRecipientBankAndAmounts() throws IOException {
        var data = new RenderData("UG-158/26", LocalDate.of(2026, 9, 7), new BigDecimal("175.5"), 10,
                new BigDecimal("1755"), "1234567890123456", "Banka Vitez", "Đurđa", "Čović",
                "Žitna 5", "Šantići", "PR-158", "Uspjeh", "Općinske stipendije", "2026/2027", 42L);
        String contract = ContractRenderer.render(ContractTemplates.DEFAULT_TEXT, ContractRenderer.values(data));
        var file = directory.resolve("ugovor.pdf");
        ContractPdf.write(file, contract);
        try (var pdf = Loader.loadPDF(file.toFile())) {
            assertEquals(1, pdf.getNumberOfPages());
            String text = pageText(pdf, 1);
            assertFalse(text.contains("{{"));
            assertTrue(text.startsWith("UGOVOR O STIPENDIRANJU br. UG-158/26 Zaključen dana 07.09.2026."));
            assertTrue(text.contains("Đurđa Čović, Žitna 5, Šantići"));
            assertTrue(text.contains("\"Općinske stipendije\" za akademsku 2026/2027 godinu"));
            assertTrue(text.contains("kategorija \"Uspjeh\", prijava broj PR-158"));
            assertTrue(text.contains("175,50 KM, u 10 mjesečnih rata, što ukupno iznosi 1755,00 KM"));
            assertTrue(text.contains("1234567890123456, otvoren kod banke Banka Vitez"));
        }
    }

    @Test
    void longUnbrokenTextStaysVisibleWithoutDroppingBosnianLetters() throws IOException {
        String identifier = "ČĆĐŠŽčćđšž".repeat(16);
        var file = directory.resolve("oznaka.pdf");
        ContractPdf.write(file, "Ugovor\r\nOznaka " + identifier + "\r\nKraj");
        try (var pdf = Loader.loadPDF(file.toFile())) {
            assertEquals("UgovorOznaka" + identifier + "Kraj", pageText(pdf, 1).replace(" ", ""));
        }
    }

    @Test
    void longContractPreservesAllClausesAcrossPageBreaks() throws IOException {
        String contract = "Ugovor o stipendiranju\n" + IntStream.rangeClosed(1, 48)
                .mapToObj(i -> "Član " + i + ".\nStipendista dostavlja potvrdu o školovanju i dokaz o upisu "
                        + "u sljedeću akademsku godinu u roku od trideset dana.")
                .collect(Collectors.joining("\n"));
        var file = directory.resolve("dugi-ugovor.pdf");
        ContractPdf.write(file, contract);
        try (var pdf = Loader.loadPDF(file.toFile())) {
            assertTrue(pdf.getNumberOfPages() >= 3);
            var pages = new ArrayList<String>();
            for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
                String text = pageText(pdf, page);
                assertFalse(text.isBlank());
                pages.add(text);
            }
            assertEquals(contract.replace('\n', ' '), String.join(" ", pages));
        }
    }

    private static String pageText(PDDocument pdf, int page) throws IOException {
        // Tekst se može pročitati iz PDF-a čak i kada izlazi izvan vidljive stranice.
        var reader = new PDFTextStripper() {
            @Override
            protected void processTextPosition(TextPosition glyph) {
                assertTrue(glyph.getX() >= 0 && glyph.getX() + glyph.getWidth() <= glyph.getPageWidth()
                                && glyph.getY() >= glyph.getHeight() && glyph.getY() <= glyph.getPageHeight(),
                        () -> "Znak izvan stranice " + page + " na poziciji " + glyph.getX() + ", " + glyph.getY());
                super.processTextPosition(glyph);
            }
        };
        reader.setStartPage(page);
        reader.setEndPage(page);
        return reader.getText(pdf).strip().replaceAll("\\s+", " ");
    }
}
