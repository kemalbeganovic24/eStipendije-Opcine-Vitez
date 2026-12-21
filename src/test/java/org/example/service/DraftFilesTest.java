package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Integrity;
import org.example.model.RequiredDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.example.service.AccountTransaction.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class DraftFilesTest {
    @TempDir Path directory;

    @Test
    void validatesContentSizeAndExtensionAndCleansUpFailedSave() throws Exception {
        var folder = directory.resolve("storage");
        var files = new DraftFiles(folder);
        var invalid = Files.writeString(directory.resolve("test.pdf"), "%PDF-1.7\ninvalid\n%%EOF");
        var source = samplePdf();
        var renamed = Files.copy(source, directory.resolve("other.txt"));
        try {
            assertThrows(IllegalArgumentException.class, () -> files.store(7, invalid, 1024));
            assertThrows(IllegalArgumentException.class, () -> files.store(7, renamed, 1024));
            assertThrows(IllegalArgumentException.class, () -> files.store(7, source, Files.size(source) - 1));
            files.store(7, source, Files.size(source));
        } finally {
            files.finish(ROLLED_BACK);
        }
        try (var contents = Files.list(folder)) {
            assertEquals(0, contents.count());
        }
        assertTrue(Files.exists(source));
    }

    @Test
    void storesGeneratedCopyAndRemovesOnlyAfterCommit() throws Exception {
        var folder = directory.resolve("storage");
        var source = samplePdf();
        var files = new DraftFiles(folder);
        var stored = files.store(7, source, new RequiredDocument().pdfLimitBytes());
        files.finish(COMMITTED);
        Path copy = folder.resolve(stored.key());
        assertEquals("prijava-7/" + stored.safeName(), stored.key());
        assertNotEquals(stored.original(), stored.safeName());
        assertEquals(Files.size(source), stored.size());
        assertEquals(-1, Files.mismatch(source, copy));
        assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source))),
                stored.hash());

        var rollback = new DraftFiles(folder);
        rollback.removeAfterCommit(7, stored.key());
        rollback.finish(ROLLED_BACK);
        assertTrue(Files.exists(copy));
        var removal = new DraftFiles(folder);
        removal.removeAfterCommit(7, stored.key());
        removal.removeAfterCommit(7, "../" + stored.original());
        removal.finish(COMMITTED);
        assertFalse(Files.exists(copy));
        assertTrue(Files.exists(source));
    }

    @Test
    void usesLowerOfCompetitionLimitAndTwelveMegabytes() {
        var requirement = new RequiredDocument();
        assertEquals(12L * 1024 * 1024, requirement.pdfLimitBytes());
        requirement.setMaksimalnoBajta(100L * 1024 * 1024);
        assertEquals(12L * 1024 * 1024, requirement.pdfLimitBytes());
        requirement.setMaksimalnoBajta(1234L);
        assertEquals(1234L, requirement.pdfLimitBytes());
    }

    @Test
    void checksHashEvenWhenSizeMatchesAndDetectsMissingCopies() throws Exception {
        var files = new DraftFiles(directory);
        var stored = files.store(7, samplePdf(), 10000);
        var document = metadata(stored, stored.key());
        var copy = directory.resolve(stored.key());
        assertEquals(Integrity.VERIFIED, files.verify(7, document));
        byte[] bytes = Files.readAllBytes(copy);
        bytes[0] ^= 1;
        Files.write(copy, bytes);
        assertEquals(Integrity.MISMATCH, files.verify(7, document));
        Files.writeString(copy, "kraći");
        assertEquals(Integrity.MISMATCH, files.verify(7, document));
        Files.delete(copy);
        assertEquals(Integrity.UNAVAILABLE, files.verify(7, document));
    }

    @Test
    void cannotReadOrDeleteOutsideApplicationAndStillSupportsOldKeys() throws Exception {
        var folder = directory.resolve("storage");
        var files = new DraftFiles(folder);
        var stored = files.store(7, samplePdf(), 10000);
        var copy = folder.resolve(stored.key());
        var legacy = Files.copy(copy, folder.resolve(stored.safeName()));
        var outside = Files.copy(copy, directory.resolve(stored.safeName()));
        for (String key : new String[]{stored.key(), "../" + stored.safeName(), outside.toString(),
                "prijava-8/../" + stored.safeName(), "prijava-8/../../" + stored.safeName()}) {
            assertEquals(Integrity.UNAVAILABLE, files.verify(8, metadata(stored, key)));
            files.removeAfterCommit(8, key);
        }
        assertEquals(Integrity.VERIFIED, files.verify(7, metadata(stored, stored.safeName())));
        files.removeAfterCommit(7, stored.safeName());
        files.finish(COMMITTED);
        assertFalse(Files.exists(legacy));
        assertTrue(Files.exists(copy));
        assertTrue(Files.exists(outside));
    }

    @Test
    void keepsBothVersionsWhenCommitOutcomeIsUnknown() throws Exception {
        var files = new DraftFiles(directory);
        var source = samplePdf();
        var first = files.store(7, source, 10000);
        files.finish(COMMITTED);
        var replacement = new DraftFiles(directory);
        replacement.removeAfterCommit(7, first.key());
        var second = replacement.store(7, source, 10000);
        replacement.finish(UNKNOWN);
        assertNotEquals(first.key(), second.key());
        assertTrue(Files.exists(directory.resolve(first.key())));
        assertTrue(Files.exists(directory.resolve(second.key())));
    }

    @Test
    void rejectsEncryptedEmptyAndUnavailableFiles() throws Exception {
        var files = new DraftFiles(directory);
        var empty = Files.createFile(directory.resolve("prazan.pdf"));
        var protectedPdf = directory.resolve("zakljucan.PDF");
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.protect(new StandardProtectionPolicy("vlasnik", "lozinka", new AccessPermission()));
            pdf.save(protectedPdf.toFile());
        }
        assertThrows(IllegalArgumentException.class, () -> files.store(7, empty, 10000));
        assertThrows(IllegalArgumentException.class, () -> files.store(7, protectedPdf, 10000));
        assertThrows(IllegalArgumentException.class, () -> files.store(7, directory.resolve("nema.pdf"), 10000));
        files.finish(ROLLED_BACK);
        assertFalse(Files.exists(directory.resolve("prijava-7")));
    }

    private DraftDocument metadata(DraftFiles.Stored stored, String key) {
        return new DraftDocument(new DraftDocument.Slot(1, null), stored.original(), 1, stored.size(), key,
                stored.hash(), Integrity.UNCHECKED);
    }

    private Path samplePdf() throws Exception {
        Path path = directory.resolve("potvrda.pdf");
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.save(path.toFile());
        }
        return path;
    }
}
