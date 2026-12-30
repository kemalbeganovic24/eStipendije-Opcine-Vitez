package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** PDF ugovora (A4, uspravno) od popunjenog teksta šablona. Prvi red teksta je naslov. */
public final class ContractPdf {
    private static final float MARGIN = 56;
    private static final float FONT_SIZE = 11;
    private static final float LEADING = 15;

    private ContractPdf() {}

    public static void write(Path target, String text) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDFont regular = font(document, "/fonts/LiberationSans-Regular.ttf");
            PDFont bold = font(document, "/fonts/LiberationSans-Bold.ttf");
            PDImageXObject logo = logo(document);
            float width = PDRectangle.A4.getWidth() - 2 * MARGIN;
            List<Line> lines = layout(text, regular, bold, width);
            PDPageContentStream out = null;
            float y = 0;
            boolean first = true;
            for (Line line : lines) {
                if (out == null || y < MARGIN + LEADING) {
                    if (out != null) out.close();
                    PDPage page = new PDPage(PDRectangle.A4);
                    document.addPage(page);
                    out = new PDPageContentStream(document, page);
                    y = PDRectangle.A4.getHeight() - MARGIN;
                    if (first) {
                        float logoHeight = 52;
                        float logoWidth = logo.getWidth() * logoHeight / logo.getHeight();
                        out.drawImage(logo, PDRectangle.A4.getWidth() - MARGIN - logoWidth, y - logoHeight,
                                logoWidth, logoHeight);
                        y -= logoHeight + 18;
                        first = false;
                    }
                }
                if (!line.text().isEmpty()) {
                    PDFont font = line.bold() ? bold : regular;
                    float x = MARGIN;
                    if (line.centered()) x += (width - font.getStringWidth(line.text()) / 1000 * line.size()) / 2;
                    out.beginText();
                    out.setFont(font, line.size());
                    out.newLineAtOffset(x, y);
                    out.showText(line.text());
                    out.endText();
                }
                y -= line.size() == FONT_SIZE ? LEADING : line.size() + 7;
            }
            if (out != null) out.close();
            if (document.getNumberOfPages() == 0) document.addPage(new PDPage(PDRectangle.A4));
            document.save(target.toFile());
        }
    }

    private record Line(String text, boolean bold, boolean centered, float size) {}

    private static List<Line> layout(String text, PDFont regular, PDFont bold, float width) throws IOException {
        List<Line> lines = new ArrayList<>();
        String[] paragraphs = text.replace("\r", "").split("\n", -1);
        for (int index = 0; index < paragraphs.length; index++) {
            String paragraph = paragraphs[index].stripTrailing();
            if (index == 0 && !paragraph.isBlank()) {
                for (String part : wrap(paragraph.strip(), bold, 15, width)) {
                    lines.add(new Line(part, true, true, 15));
                }
                continue;
            }
            boolean heading = paragraph.startsWith("Član ") && paragraph.length() < 24;
            PDFont font = heading ? bold : regular;
            if (paragraph.isBlank()) {
                lines.add(new Line("", false, false, FONT_SIZE));
                continue;
            }
            for (String part : wrap(paragraph, font, FONT_SIZE, width)) {
                lines.add(new Line(part, heading, heading, FONT_SIZE));
            }
        }
        return lines;
    }

    private static List<String> wrap(String text, PDFont font, float size, float width) throws IOException {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (font.getStringWidth(candidate) / 1000 * size > width && !current.isEmpty()) {
                result.add(current.toString());
                current = new StringBuilder(word);
            } else {
                current = new StringBuilder(candidate);
            }
        }
        result.add(current.toString());
        return result;
    }

    private static PDFont font(PDDocument document, String resource) throws IOException {
        try (InputStream stream = ContractPdf.class.getResourceAsStream(resource)) {
            if (stream == null) throw new IOException("Font za PDF nije pronađen: " + resource);
            return PDType0Font.load(document, stream);
        }
    }

    private static PDImageXObject logo(PDDocument document) throws IOException {
        try (InputStream stream = ContractPdf.class.getResourceAsStream("/img/grb-opcina-vitez-crna.png")) {
            if (stream == null) throw new IOException("Logo za PDF nije pronađen.");
            return PDImageXObject.createFromByteArray(document, stream.readAllBytes(), "logo");
        }
    }
}