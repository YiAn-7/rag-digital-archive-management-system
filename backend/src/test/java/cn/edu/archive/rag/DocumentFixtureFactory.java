package cn.edu.archive.rag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

final class DocumentFixtureFactory implements AutoCloseable {
    private final Path root;

    Path root() { return root; }

    DocumentFixtureFactory() throws IOException {
        root = Files.createTempDirectory(Path.of(System.getProperty("java.io.tmpdir")), "rag-parser-");
    }

    List<Path> textDocuments() throws IOException {
        Path text = root.resolve("notes.txt");
        Files.writeString(text, "Alpha paragraph.\n\nSecond paragraph.");
        Path word = root.resolve("notes.docx");
        try (var document = new XWPFDocument(); var output = Files.newOutputStream(word)) {
            document.createParagraph().createRun().setText("Word paragraph one.");
            document.createParagraph().createRun().setText("Word paragraph two.");
            document.write(output);
        }
        return List.of(text, word);
    }

    Path twoPagePdf() throws IOException { return pdf("text.pdf", List.of("First page text.", "Second page text.")); }
    Path scannedPdf() throws IOException { return pdf("scanned.pdf", List.of("", "")); }
    Path malformedDocx() throws IOException {
        Path path = root.resolve("bad.docx");
        Files.writeString(path, "not a docx");
        return path;
    }

    Path compressedDocx() throws IOException {
        Path path = root.resolve("compressed.docx");
        try (var document = new XWPFDocument(); var output = Files.newOutputStream(path)) {
            document.createParagraph().createRun().setText("a".repeat(2_000_000));
            document.write(output);
        }
        return path;
    }

    private Path pdf(String name, List<String> pageText) throws IOException {
        Path path = root.resolve(name);
        try (var document = new PDDocument()) {
            for (String text : pageText) {
                PDPage page = new PDPage();
                document.addPage(page);
                if (!text.isEmpty()) {
                    try (var content = new PDPageContentStream(document, page)) {
                        content.beginText();
                        content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                        content.newLineAtOffset(40, 700);
                        content.showText(text);
                        content.endText();
                    }
                }
            }
            document.save(path.toFile());
        }
        return path;
    }

    @Override
    public void close() throws IOException {
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }
}
