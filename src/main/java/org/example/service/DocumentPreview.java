package org.example.service;

import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdfparser.PDFParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** Pregled stranica bez pokretanja vanjskog PDF programa ili pisanja kopije na disk. */
public final class DocumentPreview {
    private static final int MAX_EDGE = 2400;
    private static final long MAX_IMAGE_PIXELS = 16_000_000L;
    private final byte[] content;
    private final String mime;
    private final int pages;

    public record Raster(int width, int height, int[] pixels) {}

    public static DocumentPreview forReport(byte[] pdf) {
        return new DocumentPreview(pdf, PdfValidation.MIME_TYPE);
    }

    DocumentPreview(byte[] content, String mime) {
        this.content = content.clone();
        this.mime = mime;
        try {
            if (PdfValidation.MIME_TYPE.equals(mime)) {
                try (var pdf = openPdf()) {
                    pages = pdf.getNumberOfPages();
                    if (pdf.isEncrypted() || pages < 1) {
                        throw new IOException("PDF is encrypted or empty");
                    }
                }
            } else if ("image/png".equals(mime) || "image/jpeg".equals(mime)) {
                // Zasebne slike spremne za pregled ako ih model podataka kasnije podrži.
                readImage(false);
                pages = 1;
            } else {
                throw new IllegalArgumentException("Format dokumenta nije podržan.");
            }
        } catch (IOException | RuntimeException ex) {
            throw new IllegalArgumentException("Dokument nije čitljiv ili format nije podržan.", ex);
        }
    }

    public int pageCount() {
        return pages;
    }

    public Raster render(int page, double zoom) {
        if (page < 0 || page >= pages || !Double.isFinite(zoom) || zoom < 0.5 || zoom > 2.5) {
            throw new IllegalArgumentException("Stranica ili uvećanje nije ispravno.");
        }
        try {
            BufferedImage image;
            if (PdfValidation.MIME_TYPE.equals(mime)) {
                try (var pdf = openPdf()) {
                    var box = pdf.getPage(page).getCropBox();
                    double edge = Math.max(box.getWidth(), box.getHeight());
                    if (!Double.isFinite(edge) || edge <= 0) {
                        throw new IOException("Invalid page dimensions");
                    }
                    float scale = (float) Math.min(zoom, MAX_EDGE / edge);
                    if (scale <= 0) {
                        throw new IOException("Invalid page scale");
                    }
                    var renderer = new PDFRenderer(pdf);
                    renderer.setSubsamplingAllowed(true);
                    image = renderer.renderImage(page, scale);
                }
            } else {
                image = readImage(true);
            }
            int w = image.getWidth();
            int h = image.getHeight();
            return new Raster(w, h, image.getRGB(0, 0, w, h, null, 0, w));
        } catch (IOException | RuntimeException ex) {
            throw new IllegalArgumentException("Stranicu dokumenta nije moguće prikazati.", ex);
        }
    }

    private PDDocument openPdf() throws IOException {
        var input = new RandomAccessReadBuffer(content);
        try {
            return new PDFParser(input).parse(false);
        } catch (IOException | RuntimeException ex) {
            input.close();
            throw ex;
        }
    }

    private BufferedImage readImage(boolean decode) throws IOException {
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(content))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IOException("Invalid image");
            var reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (("image/png".equals(mime) && !"png".equalsIgnoreCase(format))
                        || ("image/jpeg".equals(mime) && !"jpeg".equalsIgnoreCase(format))) {
                    throw new IOException("Unexpected image type");
                }
                reader.setInput(stream, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || (long) w * h > MAX_IMAGE_PIXELS) {
                    throw new IOException("Image dimensions exceed limit");
                }
                if (!decode) return null;
                var params = reader.getDefaultReadParam();
                int step = Math.max(1, (int) Math.ceil(Math.max(w, h) / (double) MAX_EDGE));
                params.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, params);
            } finally {
                reader.dispose();
            }
        }
    }
}
