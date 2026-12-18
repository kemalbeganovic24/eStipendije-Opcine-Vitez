package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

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
            assertThrows(IllegalArgumentException.class, () -> files.store(invalid, null));
            assertThrows(IllegalArgumentException.class, () -> files.store(renamed, null));
            assertThrows(IllegalArgumentException.class, () -> files.store(source, Files.size(source) - 1));
            files.store(source, Files.size(source));
        } finally {
            files.finish(false);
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
        var stored = files.store(source, null);
        files.finish(true);
        Path copy = folder.resolve(stored.key());
        assertNotEquals(stored.original(), stored.key());
        assertEquals(Files.size(source), stored.size());
        assertEquals(-1, Files.mismatch(source, copy));
        assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source))),
                stored.hash());

        var rollback = new DraftFiles(folder);
        rollback.removeAfterCommit(stored.key());
        rollback.finish(false);
        assertTrue(Files.exists(copy));
        var removal = new DraftFiles(folder);
        removal.removeAfterCommit(stored.key());
        removal.removeAfterCommit("../" + stored.original());
        removal.finish(true);
        assertFalse(Files.exists(copy));
        assertTrue(Files.exists(source));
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
