package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static java.nio.file.StandardOpenOption.APPEND;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

class PdfValidationTest {
    private static final int LIMIT = 10 * 1024 * 1024;
    @TempDir Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"image/png", "text/plain", "application/octet-stream"})
    void rejectsConflictingMimeEvenForAValidPdfBeforeUpload(String mime) throws IOException {
        Path source = pdf("potvrda.pdf");
        try (var system = mockStatic(Files.class, CALLS_REAL_METHODS);
             var files = new DraftFiles(directory, () -> fail("Neispravan PDF ne smije doći do R2 klijenta"))) {
            system.when(() -> Files.probeContentType(source)).thenReturn(mime);
            var error = assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(source, LIMIT));
            assertTrue(error.getMessage().contains("MIME"));
            assertThrows(IllegalArgumentException.class, () -> files.store(7, source, LIMIT));
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"application/pdf", "APPLICATION/PDF"})
    void checksContentEvenWhenMimeIsPdfOrUnknown(String mime) throws IOException {
        Path valid = pdf("dokaz.PDF");
        Path fake = Files.writeString(directory.resolve("slika.pdf"), "PNG datoteka");
        long size = Files.size(valid);
        try (var system = mockStatic(Files.class, CALLS_REAL_METHODS);
             var files = new DraftFiles(directory, () -> fail("Lažni PDF ne smije biti poslan"))) {
            system.when(() -> Files.probeContentType(valid)).thenReturn(mime);
            system.when(() -> Files.probeContentType(fake)).thenReturn(mime);
            assertEquals(size, PdfValidation.validate(valid, LIMIT));
            assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(fake, LIMIT));
            assertThrows(IllegalArgumentException.class, () -> files.store(7, fake, LIMIT));
        }
    }

    @Test
    void acceptsExactlyTenMegabytesAndRejectsOneExtraByteBeforeCopying() throws IOException {
        Path path = pdf("Potvrda.PdF");
        // Razmak prije startxref ne mijenja pozicije objekata niti pokazivač na xref.
        byte[] original = Files.readAllBytes(path);
        int offset = new String(original, ISO_8859_1).lastIndexOf("startxref");
        assertTrue(offset > 0);
        byte[] exact = new byte[LIMIT];
        int tail = LIMIT - (original.length - offset);
        System.arraycopy(original, 0, exact, 0, offset);
        Arrays.fill(exact, offset, tail, (byte) ' ');
        System.arraycopy(original, offset, exact, tail, original.length - offset);
        Files.write(path, exact);

        assertEquals(LIMIT, PdfValidation.validate(path, LIMIT));
        var storage = new DraftFiles(directory.resolve("stored"));
        assertEquals(LIMIT, storage.store(7, path, LIMIT).size());
        storage.finish(AccountTransaction.Outcome.ROLLED_BACK);

        Files.writeString(path, "\n", APPEND);
        assertEquals(LIMIT + 1L, Files.size(path));
        var error = assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(path, Long.MAX_VALUE));
        assertTrue(error.getMessage().contains("10 MB"));
        assertThrows(IllegalArgumentException.class, () -> storage.store(7, path, Long.MAX_VALUE));
        assertFalse(Files.exists(directory.resolve("stored/prijava-7")));
    }

    @Test
    void acceptsCompetitionLimitInclusivelyAndRechecksChangedFileOnSave() throws IOException {
        Path path = pdf("dokaz.pdf");
        long size = Files.size(path);
        assertEquals(size, PdfValidation.validate(path, size));
        assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(path, size - 1));
        byte[] bytes = Files.readAllBytes(path);
        bytes[0] = 'X';
        Files.write(path, bytes);
        var files = new DraftFiles(directory.resolve("stored"));
        assertThrows(IllegalArgumentException.class, () -> files.store(7, path, size));
        files.finish(AccountTransaction.Outcome.ROLLED_BACK);
        assertFalse(Files.exists(directory.resolve("stored/prijava-7")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"potvrda", "slika.jpg", "potvrda.pdf.exe", ".pdf"})
    void rejectsWrongExtensionEvenForRealPdf(String name) throws IOException {
        Path source = pdf(name);
        var error = assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(source, LIMIT));
        assertTrue(error.getMessage().contains(".pdf"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "PNG datoteka", "%PDF-1.7\n%%EOF", "%FDF-1.2\n%%EOF"})
    void rejectsEmptyOrDisguisedFiles(String content) throws IOException {
        Path path = Files.writeString(directory.resolve("lažni.pdf"), content);
        var error = assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(path, LIMIT));
        assertTrue(error.getMessage().contains("lažni.pdf"));
        assertFalse(error.getMessage().contains(directory.toString()));
    }

    @Test
    void rejectsTruncatedPdfAndEmbeddedHeader() throws IOException {
        Path path = pdf("prilog.pdf");
        String contents = Files.readString(path, ISO_8859_1);
        Files.writeString(path, contents.substring(0, contents.lastIndexOf("%%EOF")), ISO_8859_1);
        assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(path, LIMIT));
        Files.writeString(path, "drugi format\n" + contents, ISO_8859_1);
        assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(path, LIMIT));
    }

    @Test
    void rejectsMissingFileDirectoryAndZeroPages() throws IOException {
        Path missing = directory.resolve("nema.pdf");
        assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(missing, LIMIT));
        Files.createDirectory(missing);
        assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(missing, LIMIT));
        Path empty = directory.resolve("bez-stranica.pdf");
        try (var document = new PDDocument()) {
            document.save(empty.toFile());
        }
        assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(empty, LIMIT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "lozinka"})
    void rejectsEncryptionWithOrWithoutOpeningPassword(String password) throws IOException {
        Path path = directory.resolve("privatno.PDF");
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.protect(new StandardProtectionPolicy("vlasnik", password, new AccessPermission()));
            pdf.save(path.toFile());
        }
        var error = assertThrows(IllegalArgumentException.class, () -> PdfValidation.validate(path, LIMIT));
        assertTrue(error.getMessage().contains("šifriranja"));
    }

    private Path pdf(String name) throws IOException {
        Path path = directory.resolve(name);
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.save(path.toFile());
        }
        return path;
    }
}
