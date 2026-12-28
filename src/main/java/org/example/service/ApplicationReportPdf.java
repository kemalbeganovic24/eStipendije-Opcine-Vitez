package org.example.service;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.example.model.StatusDokumenta;
import org.example.util.DateTimes;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ApplicationReportPdf implements AutoCloseable {
    private static final Color NAVY = new Color(29, 56, 98);
    private static final Color TEAL = new Color(0, 104, 100);
    private static final Color GREY = new Color(71, 90, 112);
    private static final Color RED = new Color(158, 43, 33);
    private static final Color PALE = new Color(240, 245, 250);
    private static final Color ROSE = new Color(255, 239, 235);
    private final PDDocument doc;
    private final PDFont normal, bold;
    private final PDImageXObject logo;
    private final String generated = DateTimes.formatDateTime(DateTimes.nowUtc());
    private final String reference;
    private PDPageContentStream out;
    private float y;
    private String section;

    public static byte[] render(ApplicationReport report) throws IOException {
        try (var doc = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            try (var pdf = new ApplicationReportPdf(doc, report)) {
                pdf.print(report);
            }
            doc.save(bytes);
            return bytes.toByteArray();
        }
    }

    private ApplicationReportPdf(PDDocument doc, ApplicationReport report) throws IOException {
        this.doc = doc;
        reference = "Prijava br. " + value(report.details().application().getId());
        doc.getDocumentInformation().setTitle("Izvještaj o prijavi • e-Stipendije Vitez");
        try (var regular = resource("/fonts/LiberationSans-Regular.ttf");
             var strong = resource("/fonts/LiberationSans-Bold.ttf");
             var icon = resource("/img/ikonalogo.png")) {
            normal = PDType0Font.load(doc, regular);
            bold = PDType0Font.load(doc, strong);
            logo = PDImageXObject.createFromByteArray(doc, icon.readAllBytes(), "e-Stipendije Vitez");
        }
    }

    private static InputStream resource(String name) throws IOException {
        var stream = ApplicationReportPdf.class.getResourceAsStream(name);
        if (stream == null) throw new IOException("Nedostaje resurs " + name);
        return stream;
    }

    private void page() throws IOException {
        close();
        var page = new PDPage(PDRectangle.A4);
        doc.addPage(page);
        out = new PDPageContentStream(doc, page);
        out.drawImage(logo, 24, 765, 64, 64);
        text(84, 799, bold, 17, NAVY, "e-Stipendije Vitez");
        text(85, 783, normal, 10, GREY, "Općina Vitez  /  Studentske stipendije");
        text(437, 800, bold, 8, TEAL, "DATUM IZDAVANJA");
        text(437, 783, normal, 11, NAVY, generated);
        box(36, 764, 523, 2, TEAL);
        box(36, 45, 523, 1, PALE);
        text(36, 29, normal, 9, GREY, reference + "    •    Povjerljivo — lični podaci");
        text(488, 29, bold, 9, NAVY, "Stranica " + doc.getNumberOfPages());
        y = 749;
    }

    private void print(ApplicationReport report) throws IOException {
        var d = report.details();
        var app = d.application();
        var s = d.student();
        page();
        text(36, y - 15, bold, 19, NAVY, "Izvještaj o prijavi kandidata");
        y -= 27;
        for (var line : wrap(d.candidateAccount().fullName(), bold, 15, 520)) {
            text(36, y - 13, bold, 15, TEAL, line);
            y -= 18;
        }
        int missing = report.missing().size();
        y -= 10;
        box(36, y - 32, 523, 32, missing > 0 ? ROSE : PALE);
        text(46, y - 20, bold, 10, NAVY, "Priloženi PDF dokumenti   " + report.files().size());
        text(284, y - 20, bold, 10, missing > 0 ? RED : TEAL, missing > 0
                ? "Nedostaju obavezni dokumenti   " + missing : "Svi obavezni prilozi su evidentirani");
        y -= 36;
        section("01     Podaci o prijavi");
        row("Konkurs", value(d.competition().getNaziv()) + "  /  " + value(d.competition().getAkademskaGodina()));
        row("Kategorija", report.category());
        row("Broj protokola", app.getBrojProtokola());
        row("Status prijave", label(app.getStatus()) + "    •    Zaprimljeno  " + value(DateTimes.formatDateTime(app.getVrijemeZaprimanja())));
        if (app.getNapomena() != null && !app.getNapomena().isBlank()) row("Napomena", app.getNapomena());

        section("02     Kandidat i studij");
        row("Datum rođenja", s.getDatumRodjenja() == null ? null :
                s.getDatumRodjenja().format(DateTimeFormatter.ofPattern("dd.MM.uuuu.")));
        row("Kontakt", value(d.candidateAccount().user().getEmail()) + "    •    " + value(s.getTelefon()));
        row("Prebivalište", value(s.getAdresa()) + ", " + value(s.getMjesto()) + "  /  " + value(s.getOpcina()));
        row("Univerzitet", first(app.getUniverzitetSnapshot(), s.getNazivUniverziteta()));
        row("Fakultet", first(app.getFakultetSnapshot(), s.getNazivFakulteta()));
        row("Smjer", first(app.getSmjerSnapshot(), s.getSmjer()));
        row("Studij", "Ciklus  " + value(app.getCiklusStudijaSnapshot()) + "    •    Godina  "
                + value(app.getGodinaStudijaSnapshot()) + "    •    Prosjek  " + value(app.getProsjekOcjenaSnapshot()));

        section("03     Domaćinstvo  /  " + d.household().size());
        if (d.household().isEmpty()) row("Kućna lista", "Nema evidentiranih članova.");
        for (var member : d.household()) {
            var total = member.incomes().stream().map(i -> i.amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
            row(label(member.relation()), member.name() + "  (" + member.birthYear() + ")    •    "
                    + label(member.status()) + (member.incomes().isEmpty() ? "" : "    •    " + value(total) + " KM mjesečno"));
        }
        section("04     Dokumentacija");
        for (String name : report.missing()) block("NEDOSTAJE", name, true);
        if (report.files().isEmpty()) row("Priloženi PDF-ovi", "Nema evidentiranih datoteka.");
        for (var file : report.files()) {
            String title = file.type() + (file.slot().incomeType() == null ? ApplicationReport.member(d, file.slot()) : "");
            String note = file.note() == null || file.note().isBlank() ? "" : "\nNapomena komisije · " + file.note();
            String status = switch (file.status()) {
                case ODOBREN -> "Odobren";
                case NA_CEKANJU -> "Na čekanju";
                case DOPUNA_TRAZENA -> "Tražena dopuna";
                case ODBIJEN -> "Odbijen";
            };
            block(status, title + "\n" + file.name() + "   •   v" + file.version() + "   •   "
                    + value(DateTimes.formatDateTime(file.uploadedAt())) + note,
                    file.status() == StatusDokumenta.ODBIJEN || file.status() == StatusDokumenta.DOPUNA_TRAZENA);
        }
    }

    private static String first(String snapshot, String fallback) {
        return snapshot == null || snapshot.isBlank() ? fallback : snapshot;
    }

    private static String value(Object o) {
        if (o instanceof BigDecimal number) return number.toPlainString().replace('.', ',');
        return o == null || o.toString().isBlank() ? "—" : o.toString();
    }

    private static String label(Enum<?> e) {
        if (e == null) return "—";
        return switch (e.name()) {
            case "DRAFT" -> "Nacrt";
            case "DOPUNA_TRAZENA" -> "Tražena dopuna";
            case "ZALBA" -> "Žalba";
            case "KONACNA" -> "Konačna";
            case "POVUCENA" -> "Povučena";
            case "SUPRUZNIK" -> "Supružnik";
            case "STUDENT_UCENIK" -> "Student / učenik";
            case "DJED_NANA" -> "Djed / nana";
            default -> e.name().substring(0, 1) + e.name().substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
        };
    }

    private void section(String name) throws IOException {
        section = name;
        if (y < 135) page();
        heading(name);
    }

    private void heading(String name) throws IOException {
        y -= 9;
        box(36, y - 22, 523, 22, NAVY);
        text(46, y - 15, bold, 10, Color.WHITE, name);
        y -= 22;
    }

    private void row(String key, String data) throws IOException {
        block(key, data, false);
    }

    private void block(String key, String data, boolean warning) throws IOException {
        var lines = wrap(value(data), normal, 10, 379);
        if (y - Math.min(530, 9 + 13 * lines.size()) < 57 && y < 700) {
            page();
            heading(section + "   /   nastavak");
        }
        int i = 0;
        while (i < lines.size()) {
            if (y < 79) {
                page();
                heading(section + "   /   nastavak");
            }
            int count = Math.min(lines.size() - i, (int) ((y - 66) / 13));
            float height = count * 13 + 9;
            if (warning) box(36, y - height, 523, height, ROSE);
            text(46, y - 14, bold, 9, warning ? RED : GREY, key);
            for (int j = 0; j < count; j++) {
                text(169, y - 14 - 13 * j, normal, 10, warning ? RED : NAVY, lines.get(i++));
            }
            y -= height;
            box(36, y, 523, 0.7f, PALE);
        }
    }

    private List<String> wrap(String input, PDFont font, float size, float width) throws IOException {
        List<String> result = new ArrayList<>();
        for (String paragraph : input.split("\\R")) {
            var line = new StringBuilder();
            float used = 0;
            for (int cp : paragraph.strip().codePoints().toArray()) {
                String glyph = Character.isWhitespace(cp) ? " " : Character.toString(cp);
                float advance;
                try {
                    advance = font.getStringWidth(glyph) * size / 1000;
                } catch (IllegalArgumentException unsupported) {
                    glyph = "?";
                    advance = font.getStringWidth(glyph) * size / 1000;
                }
                if (used + advance > width) {
                    int space = line.lastIndexOf(" ");
                    int cut = space > 0 ? space : line.length();
                    result.add(line.substring(0, cut));
                    line = new StringBuilder(line.substring(cut).stripLeading());
                    used = font.getStringWidth(line.toString()) * size / 1000;
                }
                if (line.isEmpty() && glyph.equals(" ")) continue;
                line.append(glyph);
                used += advance;
            }
            if (!line.isEmpty()) result.add(line.toString());
        }
        return result;
    }

    private void box(float x, float bottom, float w, float h, Color color) throws IOException {
        out.setNonStrokingColor(color);
        out.addRect(x, bottom, w, h);
        out.fill();
    }

    private void text(float x, float baseline, PDFont font, float size, Color color, String text) throws IOException {
        out.beginText();
        out.setNonStrokingColor(color);
        out.setFont(font, size);
        out.newLineAtOffset(x, baseline);
        out.showText(text);
        out.endText();
    }

    @Override public void close() throws IOException {
        if (out != null) out.close();
    }
}
