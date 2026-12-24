package cn.edu.archive.rag.parse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.springframework.stereotype.Component;

@Component
public class TikaDocumentParser implements DocumentParser {
    private final Tika tika = new Tika();

    @Override
    public ParsedDocument parse(Path trustedFile) {
        String extension = extension(trustedFile);
        try {
            String mediaType = tika.detect(trustedFile);
            if (extension.equals("pdf") && mediaType.equals("application/pdf")) return parsePdf(trustedFile);
            if (extension.equals("docx") && mediaType.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document")) {
                return parseText(tika.parseToString(trustedFile));
            }
            if (extension.equals("txt") && mediaType.startsWith("text/")) return parseText(tika.parseToString(trustedFile));
            throw new IllegalArgumentException("Unsupported document format");
        } catch (IOException | TikaException exception) {
            throw new IllegalArgumentException("Document is unreadable or has no extractable text", exception);
        }
    }

    private ParsedDocument parsePdf(Path file) throws IOException {
        List<ParsedBlock> blocks = new ArrayList<>();
        try (var document = Loader.loadPDF(file.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                addBlocks(blocks, stripper.getText(document), page);
            }
        }
        if (blocks.isEmpty()) throw new IllegalArgumentException("Document has no extractable text");
        return new ParsedDocument(blocks);
    }

    private ParsedDocument parseText(String extracted) {
        List<ParsedBlock> blocks = new ArrayList<>();
        addBlocks(blocks, extracted, 1);
        if (blocks.isEmpty()) throw new IllegalArgumentException("Document has no extractable text");
        return new ParsedDocument(blocks);
    }

    private void addBlocks(List<ParsedBlock> blocks, String text, int page) {
        int paragraph = blocks.size();
        for (String line : text.split("\\R")) {
            String normalized = line.strip();
            if (!normalized.isEmpty()) blocks.add(new ParsedBlock(normalized, page, ++paragraph));
        }
    }

    private String extension(Path file) {
        if (file == null || !Files.isRegularFile(file)) throw new IllegalArgumentException("Document file is unavailable");
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
