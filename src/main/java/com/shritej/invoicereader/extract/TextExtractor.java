package com.shritej.invoicereader.extract;

import com.shritej.invoicereader.ReaderProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

/**
 * Turns an upload into plain text.
 * PDF with a text layer → PDFBox. Scanned PDF (little text) → render pages at 300 DPI and OCR with Tesseract.
 * JPG/PNG → Tesseract. Anything else → treated as UTF-8 text.
 */
@Component
public class TextExtractor {
    public record Result(String text, String method) {}

    private final ReaderProperties.Ocr ocr;

    public TextExtractor(ReaderProperties props) { this.ocr = props.ocr(); }

    public Result extract(String fileName, byte[] bytes) throws IOException {
        String name = fileName == null ? "" : fileName.toLowerCase();
        if (name.endsWith(".pdf") || isPdf(bytes)) {
            try (PDDocument doc = Loader.loadPDF(bytes)) {
                String text = new PDFTextStripper().getText(doc);
                if (text.strip().length() >= 40) return new Result(text, "pdf-text");
                StringBuilder sb = new StringBuilder();
                PDFRenderer r = new PDFRenderer(doc);
                for (int i = 0; i < Math.min(doc.getNumberOfPages(), 5); i++) {
                    Path img = Files.createTempFile("inv", ".png");
                    try {
                        javax.imageio.ImageIO.write(r.renderImageWithDPI(i, 300, ImageType.GRAY), "png", img.toFile());
                        sb.append(tesseract(img)).append('\n');
                    } finally {
                        Files.deleteIfExists(img);
                    }
                }
                return new Result(sb.toString(), "pdf-ocr");
            }
        }
        if (name.matches(".*\\.(png|jpe?g|tiff?|bmp)$")) {
            Path img = Files.createTempFile("inv", name.substring(name.lastIndexOf('.')));
            try {
                Files.write(img, bytes);
                return new Result(tesseract(img), "image-ocr");
            } finally {
                Files.deleteIfExists(img);
            }
        }
        return new Result(new String(bytes, StandardCharsets.UTF_8), "text");
    }

    private static boolean isPdf(byte[] b) { return b.length > 4 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F'; }

    private String tesseract(Path image) throws IOException {
        Process p;
        try {
            p = new ProcessBuilder(ocr.tesseractPath(), image.toString(), "stdout", "-l", ocr.language()).redirectErrorStream(false).start();
        } catch (IOException e) {
            throw new IOException("OCR needs Tesseract installed (" + ocr.tesseractPath() + " not found). Use the Docker image or install tesseract-ocr.", e);
        }
        try {
            if (!p.waitFor(60, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new IOException("Tesseract timed out");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
        return new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
