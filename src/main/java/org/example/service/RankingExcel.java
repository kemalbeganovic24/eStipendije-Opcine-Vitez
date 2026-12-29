package org.example.service;

import org.example.dao.RankingDao.Row;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Izvoz rang-liste u .xlsx bez vanjskih biblioteka (OOXML se piše direktno). */
public final class RankingExcel {
    private static final String[] HEADERS = {"R/br.", "Prezime i ime", "Prosjek", "God. studija", "Fakultet",
            "Prihod po članu", "Ukupan broj bodova", "Status", "Napomena (izjednačenje)", "Protokol"};
    private static final int[] WIDTHS = {7, 30, 10, 12, 38, 16, 18, 16, 28, 26};
    private static final int STYLE_TITLE = 1;
    private static final int STYLE_HEADER = 2;
    private static final int STYLE_NUMBER = 3;

    private RankingExcel() {}

    public static void write(Path target, String title, String number, List<String> info, List<Row> rows)
            throws IOException {
        try (OutputStream file = Files.newOutputStream(target); ZipOutputStream zip = new ZipOutputStream(file)) {
            entry(zip, "[Content_Types].xml", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                    <Default Extension="xml" ContentType="application/xml"/>
                    <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                    <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                    <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                    </Types>""");
            entry(zip, "_rels/.rels", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                    </Relationships>""");
            entry(zip, "xl/workbook.xml", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                    <sheets><sheet name="Rang-lista" sheetId="1" r:id="rId1"/></sheets>
                    </workbook>""");
            entry(zip, "xl/_rels/workbook.xml.rels", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                    <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
                    </Relationships>""");
            entry(zip, "xl/styles.xml", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                    <fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>
                    <fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>
                    <fill><patternFill patternType="solid"><fgColor rgb="FF92D050"/><bgColor indexed="64"/></patternFill></fill></fills>
                    <borders count="2"><border><left/><right/><top/><bottom/><diagonal/></border>
                    <border><left style="thin"><color auto="1"/></left><right style="thin"><color auto="1"/></right><top style="thin"><color auto="1"/></top><bottom style="thin"><color auto="1"/></bottom><diagonal/></border></borders>
                    <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
                    <cellXfs count="4">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
                    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
                    <xf numFmtId="2" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
                    </cellXfs>
                    <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
                    </styleSheet>""");
            entry(zip, "xl/worksheets/sheet1.xml", sheet(title, number, info, rows));
        }
    }

    static String sheet(String title, String number, List<String> info, List<Row> rows) {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
                .append("<sheetViews><sheetView workbookViewId=\"0\"/></sheetViews><cols>");
        for (int i = 0; i < WIDTHS.length; i++) {
            xml.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1)
                    .append("\" width=\"").append(WIDTHS[i]).append("\" customWidth=\"1\"/>");
        }
        xml.append("</cols><sheetData>");
        int row = 1;
        List<String> top = new ArrayList<>();
        top.add("OPĆINA VITEZ");
        if (number != null && !number.isBlank()) top.add("Broj: " + number.strip());
        top.add("PREDMET: " + title);
        top.addAll(info);
        for (int i = 0; i < top.size(); i++) {
            xml.append("<row r=\"").append(row).append("\">")
                    .append(text(ref(0, row), top.get(i), i == 0 || i == top.size() - info.size() - 1 ? STYLE_TITLE : 0))
                    .append("</row>");
            row++;
        }
        row++;
        xml.append("<row r=\"").append(row).append("\" ht=\"32\" customHeight=\"1\">");
        for (int i = 0; i < HEADERS.length; i++) xml.append(text(ref(i, row), HEADERS[i], STYLE_HEADER));
        xml.append("</row>");
        row++;
        for (Row r : rows) {
            xml.append("<row r=\"").append(row).append("\">")
                    .append(number(ref(0, row), r.position()))
                    .append(text(ref(1, row), r.lastName() + " " + r.firstName(), 0))
                    .append(number(ref(2, row), r.average()))
                    .append(r.studyYear() == null ? "" : number(ref(3, row), r.studyYear()))
                    .append(text(ref(4, row), r.faculty() == null ? "" : r.faculty(), 0))
                    .append(number(ref(5, row), r.incomePerMember()))
                    .append(number(ref(6, row), r.total()))
                    .append(text(ref(7, row), RankingPdf.result(r.status()), 0))
                    .append(text(ref(8, row), RankingPdf.tie(r.tieBreaker()), 0))
                    .append(text(ref(9, row), r.protocol() == null ? "" : r.protocol(), 0))
                    .append("</row>");
            row++;
        }
        return xml.append("</sheetData></worksheet>").toString();
    }

    private static String number(String ref, Number value) {
        if (value == null) return "";
        String plain = value instanceof BigDecimal decimal ? decimal.toPlainString() : value.toString();
        int style = value instanceof BigDecimal ? STYLE_NUMBER : 0;
        return "<c r=\"" + ref + "\" s=\"" + style + "\"><v>" + plain + "</v></c>";
    }

    private static String text(String ref, String value, int style) {
        return "<c r=\"" + ref + "\" s=\"" + style + "\" t=\"inlineStr\"><is><t xml:space=\"preserve\">"
                + escape(value) + "</t></is></c>";
    }

    private static String ref(int column, int row) {
        return (char) ('A' + column) + Integer.toString(row);
    }

    static String escape(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (char c : value.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                default -> {
                    if (c >= 0x20 || c == '\t' || c == '\n' || c == '\r') out.append(c);
                }
            }
        }
        return out.toString();
    }

    private static void entry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
