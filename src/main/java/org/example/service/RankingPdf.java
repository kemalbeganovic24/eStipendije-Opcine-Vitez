package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.example.dao.RankingDao.Row;
import org.example.util.DateTimes;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;

public final class RankingPdf {
    private static final float MARGIN = 36;
    private static final float ROW_HEIGHT = 17;
    private static final String ORGANIZATION = "POVJERENSTVO/KOMISIJA ZA DODJELU STUDENTSKIH STIPENDIJA";
    private static final String[] HEADERS = {"R/br.", "Prezime i ime", "Prosjek", "God. studija", "Fakultet",
            "Prihod po članu", "Ukupan broj bodova", "Status", "Napomena (izjednačenje)"};
    private static final float[] WIDTHS = {34, 140, 44, 48, 150, 62, 84, 56, 152};
    private static final float[] HEADER_COLOR = {0.57f, 0.82f, 0.31f};

    private RankingPdf() {}

    public static void write(Path target, String title, String number, List<String> info, List<Row> rows)
            throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDFont regular = font(document, "/fonts/LiberationSans-Regular.ttf");
            PDFont bold = font(document, "/fonts/LiberationSans-Bold.ttf");
            PDImageXObject logo = logo(document);
            PDRectangle size = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
            int index = 0;
            boolean first = true;
            do {
                PDPage page = new PDPage(size);
                document.addPage(page);
                try (PDPageContentStream out = new PDPageContentStream(document, page)) {
                    float y = size.getHeight() - MARGIN;
                    if (first) {
                        float logoHeight = 56;
                        float logoWidth = logo.getWidth() * logoHeight / logo.getHeight();
                        out.drawImage(logo, size.getWidth() - MARGIN - logoWidth, y - logoHeight, logoWidth, logoHeight);
                        text(out, bold, 11, MARGIN, y - 11, "OPĆINA VITEZ");
                        text(out, bold, 10, MARGIN, y - 26, ORGANIZATION);
                        float headerY = y - 40;
                        if (number != null && !number.isBlank()) {
                            for (String part : PdfText.wrap("Broj: " + number.strip(), regular, 10, sum() - logoWidth - 8)) {
                                text(out, regular, 10, MARGIN, headerY, part);
                                headerY -= 14;
                            }
                        }
                        text(out, regular, 10, MARGIN, headerY,
                                "Dana, " + DateTimes.formatDate(DateTimes.nowUtc()) + " g.");
                        y = Math.min(y - logoHeight, headerY) - 24;
                        for (String part : PdfText.wrap("PREDMET: " + title, bold, 11, sum())) {
                            text(out, bold, 11, MARGIN, y - 11, part);
                            y -= 20;
                        }
                        for (String line : info) {
                            for (String part : PdfText.wrap(line, regular, 9, sum())) {
                                text(out, regular, 9, MARGIN, y - 9, part);
                                y -= 13;
                            }
                        }
                        y -= 8;
                        first = false;
                    }
                    header(out, bold, y);
                    y -= ROW_HEIGHT;
                    while (index < rows.size() && y - ROW_HEIGHT >= MARGIN) {
                        row(out, regular, y, rows.get(index));
                        y -= ROW_HEIGHT;
                        index++;
                    }
                }
            } while (index < rows.size());
            document.save(target.toFile());
        }
    }

    private static PDFont font(PDDocument document, String resource) throws IOException {
        try (InputStream stream = RankingPdf.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IOException("Font za PDF nije pronađen: " + resource);
            }
            return PDType0Font.load(document, stream);
        }
    }

    private static PDImageXObject logo(PDDocument document) throws IOException {
        try (InputStream stream = RankingPdf.class.getResourceAsStream("/img/grb-opcina-vitez-crna.png")) {
            if (stream == null) {
                throw new IOException("Logo za PDF nije pronađen.");
            }
            return PDImageXObject.createFromByteArray(document, stream.readAllBytes(), "logo");
        }
    }

    private static void header(PDPageContentStream out, PDFont bold, float top) throws IOException {
        out.setNonStrokingColor(HEADER_COLOR[0], HEADER_COLOR[1], HEADER_COLOR[2]);
        out.addRect(MARGIN, top - ROW_HEIGHT, sum(), ROW_HEIGHT);
        out.fill();
        out.setNonStrokingColor(0f);
        float x = MARGIN;
        for (int i = 0; i < HEADERS.length; i++) {
            text(out, bold, 7.5f, x + 2, top - 11, fit(bold, 7.5f, HEADERS[i], WIDTHS[i] - 4));
            x += WIDTHS[i];
        }
        grid(out, top);
    }

    private static void row(PDPageContentStream out, PDFont regular, float top, Row row) throws IOException {
        String[] cells = {Integer.toString(row.position()), row.lastName() + " " + row.firstName(),
                number(row.average()), row.studyYear() == null ? "" : row.studyYear().toString(),
                row.faculty() == null ? "" : row.faculty().toUpperCase(), number(row.incomePerMember()),
                number(row.total()), result(row.status()), tie(row.tieBreaker())};
        float x = MARGIN;
        for (int i = 0; i < cells.length; i++) {
            text(out, regular, 8, x + 2, top - 11.5f, fit(regular, 8, cells[i], WIDTHS[i] - 4));
            x += WIDTHS[i];
        }
        grid(out, top);
    }

    private static void grid(PDPageContentStream out, float top) throws IOException {
        out.setStrokingColor(0.6f);
        out.setLineWidth(0.5f);
        out.addRect(MARGIN, top - ROW_HEIGHT, sum(), ROW_HEIGHT);
        float x = MARGIN;
        for (int i = 0; i < WIDTHS.length - 1; i++) {
            x += WIDTHS[i];
            out.moveTo(x, top);
            out.lineTo(x, top - ROW_HEIGHT);
        }
        out.stroke();
        out.setStrokingColor(0f);
    }

    private static void text(PDPageContentStream out, PDFont font, float size, float x, float y, String value)
            throws IOException {
        out.beginText();
        out.setFont(font, size);
        out.newLineAtOffset(x, y);
        out.showText(value);
        out.endText();
    }

    private static String fit(PDFont font, float size, String value, float width) throws IOException {
        String text = value == null ? "" : value;
        if (font.getStringWidth(text) / 1000 * size <= width) {
            return text;
        }
        while (!text.isEmpty() && font.getStringWidth(text + "…") / 1000 * size > width) {
            text = text.substring(0, text.length() - 1);
        }
        return text + "…";
    }

    private static float sum() {
        float total = 0;
        for (float width : WIDTHS) {
            total += width;
        }
        return total;
    }

    private static String number(BigDecimal value) {
        return value == null ? "—" : value.toPlainString().replace('.', ',');
    }

    public static String result(String status) {
        return switch (status) {
            case "OSTVARIO" -> "Ostvario";
            case "ISPOD_CRTE" -> "Ispod crte";
            default -> "Odbijen";
        };
    }

    public static String tie(String rule) {
        if (rule == null) {
            return "";
        }
        return switch (rule) {
            case "VISI_PROSJEK" -> "Viši prosjek";
            case "NIZI_PRIHOD_PO_CLANU" -> "Niži prihod po članu";
            case "VISA_GODINA_STUDIJA" -> "Viša godina studija";
            case "RANIJE_VRIJEME_PRIJAVE" -> "Ranija prijava";
            default -> rule;
        };
    }
}
