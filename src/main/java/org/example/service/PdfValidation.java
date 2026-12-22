package org.example.service;

import org.apache.pdfbox.io.RandomAccessReadBufferedFile;
import org.apache.pdfbox.pdfparser.PDFParser;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.example.model.RequiredDocument;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Arrays;
import java.util.Locale;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Ista pravila za odabir datoteke i za kopiju koja se povezuje s prijavom. */
public final class PdfValidation {
    static final String MIME_TYPE = "application/pdf";
    private static final byte[] HEADER = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private PdfValidation() {}

    public static long validate(Path source, long maximum) {
        long size = checkSource(source, maximum);
        checkContent(source, source.getFileName().toString());
        return size;
    }

    static long checkSource(Path source, long maximum) {
        if (source == null || source.getFileName() == null) {
            throw new IllegalArgumentException("Odaberite PDF dokument.");
        }
        String name = source.getFileName().toString();
        if (name.length() > 255) {
            throw new IllegalArgumentException("Naziv PDF dokumenta može imati najviše 255 znakova.");
        }
        if (!name.toLowerCase(Locale.ROOT).endsWith(".pdf") || name.substring(0, name.length() - 4).isBlank()) {
            throw new IllegalArgumentException("„" + name + "” nema ispravan naziv. Odaberite datoteku s nastavkom .pdf.");
        }
        try {
            var attributes = Files.readAttributes(source, BasicFileAttributes.class, NOFOLLOW_LINKS);
            if (!attributes.isRegularFile()) {
                throw new IllegalArgumentException("„" + name + "” nije obična datoteka. Odaberite PDF dokument.");
            }
            checkSize(name, attributes.size(), maximum);
            String mimeType = Files.probeContentType(source);
            // Ako sistem ne prepoznaje MIME tip, format i dalje moraju potvrditi zaglavlje i PDFBox.
            if (mimeType != null && !MIME_TYPE.equalsIgnoreCase(mimeType)) {
                throw new IllegalArgumentException("„" + name + "” nema MIME tip application/pdf.");
            }
            return attributes.size();
        } catch (IOException exception) {
            throw new IllegalArgumentException("Datoteka „" + name + "” nije dostupna. Odaberite je ponovo.", exception);
        }
    }

    static void checkSize(String name, long size, long maximum) {
        if (size <= 0) {
            throw new IllegalArgumentException("Datoteka „" + name + "” je prazna.");
        }
        long limit = Math.min(maximum, RequiredDocument.MAX_PDF_BYTES);
        if (size > limit) {
            throw new IllegalArgumentException("„" + name + "” prelazi dozvoljenu veličinu od " + sizeLabel(limit) + ".");
        }
    }

    static void checkContent(Path path, String name) {
        try (var input = new RandomAccessReadBufferedFile(path)) {
            byte[] header = new byte[HEADER.length];
            input.readFully(header);
            if (!Arrays.equals(header, HEADER)) {
                throw new IllegalArgumentException("Sadržaj datoteke „" + name + "” nije u PDF formatu.");
            }
            input.seek(0);
            // Strogi način sprečava automatsku popravku oštećenog PDF-a pri provjeri.
            try (var pdf = new PDFParser(input).parse(false)) {
                if (pdf.isEncrypted()) {
                    throw encrypted(name);
                }
                if (pdf.getNumberOfPages() < 1) {
                    throw new IllegalArgumentException("PDF „" + name + "” mora imati barem jednu stranicu.");
                }
            }
        } catch (InvalidPasswordException exception) {
            throw encrypted(name);
        } catch (IOException exception) {
            throw new IllegalArgumentException("„" + name + "” nije čitljiv PDF. Provjerite sadržaj datoteke.", exception);
        }
    }

    private static IllegalArgumentException encrypted(String name) {
        return new IllegalArgumentException("„" + name + "” je zaštićen. Odaberite PDF bez šifriranja i lozinke.");
    }

    public static String sizeLabel(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        boolean mb = bytes >= 1024 * 1024;
        BigDecimal value = BigDecimal.valueOf(bytes).divide(BigDecimal.valueOf(mb ? 1024 * 1024 : 1024),
                2, RoundingMode.HALF_UP);
        return value.stripTrailingZeros().toPlainString().replace('.', ',') + (mb ? " MB" : " KB");
    }
}
