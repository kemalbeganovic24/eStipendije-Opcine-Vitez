package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class DocumentPreviewTest {
    @Test
    void pdfPagesCanBeRenderedSeparately() throws Exception {
        byte[] pdf;
        try (var document = new PDDocument(); var output = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            document.addPage(new PDPage());
            document.save(output);
            pdf = output.toByteArray();
        }
        var preview = new DocumentPreview(pdf, "application/pdf");
        assertEquals(2, preview.pageCount());
        var image = preview.render(1, 1);
        assertTrue(image.width() > 0 && image.height() > 0);
        assertEquals(image.width() * image.height(), image.pixels().length);
        assertThrows(IllegalArgumentException.class, () -> preview.render(2, 1));
        assertThrows(IllegalArgumentException.class, () -> preview.render(0, 10));
    }

    @Test
    void pngCanBeRenderedByReusableViewer() throws Exception {
        var output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(12, 8, BufferedImage.TYPE_INT_RGB), "png", output));
        var preview = new DocumentPreview(output.toByteArray(), "image/png");
        assertEquals(1, preview.pageCount());
        assertEquals(12, preview.render(0, 1).width());
        assertThrows(IllegalArgumentException.class, () -> new DocumentPreview(output.toByteArray(), "image/jpeg"));
    }

    @Test
    void corruptPdfAndUnknownMimeAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new DocumentPreview(new byte[]{1, 2}, "application/pdf"));
        assertThrows(IllegalArgumentException.class, () -> new DocumentPreview(new byte[]{1, 2}, "text/html"));
    }
}
