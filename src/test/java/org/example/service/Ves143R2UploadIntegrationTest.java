package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.model.RequiredDocument;
import org.example.util.AppConfig;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

@Tag("integration")
@EnabledIfSystemProperty(named = "ves143.test.bucket", matches = ".+")
class Ves143R2UploadIntegrationTest {
    @TempDir Path directory;

    @Test
    void uploadsGeneratedPdfAndReadsBackTheSameContentAndMetadata() throws Exception {
        Path source = directory.resolve("VES-143.PDF");
        try (var pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.save(source.toFile());
        }
        byte[] original = Files.readAllBytes(source);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(original));

        try (var storage = testStorage()) {
            var files = new DraftFiles(directory, () -> storage);
            var stored = files.store(143, source, RequiredDocument.MAX_PDF_BYTES);
            try (var input = storage.download(stored.key())) {
                assertEquals("r2/prijava-143/" + stored.safeName(), stored.key());
                assertTrue(stored.safeName().matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}[.]pdf"));
                assertEquals(original.length, stored.size());
                assertEquals(hash, stored.hash());
                var response = assertInstanceOf(ResponseInputStream.class, input);
                var metadata = assertInstanceOf(GetObjectResponse.class, response.response());
                assertEquals("application/pdf", metadata.contentType());
                assertEquals(stored.size(), metadata.contentLength());
                assertArrayEquals(original, input.readNBytes(original.length + 1));
            } finally {
                storage.delete(stored.key());
            }
        }
    }

    private static FileStorageService testStorage() {
        String bucket = System.getProperty("ves143.test.bucket").strip();
        assertFalse(bucket.isBlank(), "Navedite naziv testnog bucketa.");
        // Samo za konstrukciju klijenta mijenjamo naziv bucketa. SDK i mrežni pozivi su stvarni.
        try (var config = mockStatic(AppConfig.class, CALLS_REAL_METHODS)) {
            config.when(() -> AppConfig.get("r2.bucket")).thenReturn(bucket);
            return new FileStorageService();
        }
    }
}
