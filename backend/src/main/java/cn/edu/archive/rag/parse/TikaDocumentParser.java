package cn.edu.archive.rag.parse;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.apache.tika.exception.WriteLimitReachedException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.SecureContentHandler;
import org.apache.tika.sax.ToTextContentHandler;
import org.apache.tika.sax.WriteOutContentHandler;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

@Component
public class TikaDocumentParser implements DocumentParser {
    private static final long MAX_EXPANDED_BYTES = 64L * 1024 * 1024;
    private static final long MAX_COMPRESSION_RATIO = 100;
    private static final int MAX_XML_DEPTH = 40;
    private static final int MAX_PACKAGE_ENTRY_DEPTH = 10;

    static {
        ZipSecureFile.setMinInflateRatio(1.0 / MAX_COMPRESSION_RATIO);
        ZipSecureFile.setMaxEntrySize(MAX_EXPANDED_BYTES);
        ZipSecureFile.setMaxFileCount(10_000);
        ZipSecureFile.setMaxTextSize(2_000_000);
    }

    private final Tika tika = new Tika();
    private final AutoDetectParser parser = new AutoDetectParser();
    private final int maxExtractedCharacters;
    private final int maxPdfPages;

    public TikaDocumentParser() {
        this(2_000_000, 1_000);
    }

    public TikaDocumentParser(
            @Value("${archive.rag.max-extracted-characters:2000000}") int maxExtractedCharacters,
            @Value("${archive.rag.max-pdf-pages:1000}") int maxPdfPages) {
        if (maxExtractedCharacters < 1 || maxPdfPages < 1) {
            throw new IllegalArgumentException("Document parsing limits must be positive");
        }
        this.maxExtractedCharacters = maxExtractedCharacters;
        this.maxPdfPages = maxPdfPages;
    }

    @Override
    public ParsedDocument parse(Path trustedFile) {
        validateFile(trustedFile);
        String extension = extension(trustedFile);
        try {
            String mediaType = tika.detect(trustedFile);
            if (extension.equals("pdf") && mediaType.equals("application/pdf")) return parsePdf(trustedFile);
            if (extension.equals("docx") && mediaType.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document")) {
                validateZipContainer(trustedFile);
                return parseText(parseWithLimits(trustedFile));
            }
            if (extension.equals("txt") && mediaType.startsWith("text/")) return parseText(parseWithLimits(trustedFile));
            throw new DocumentParseException(HttpStatus.UNPROCESSABLE_ENTITY, "Unsupported document format");
        } catch (DocumentParseException exception) {
            throw exception;
        } catch (IOException | TikaException exception) {
            throw new DocumentParseException(HttpStatus.UNPROCESSABLE_ENTITY, "Document is unreadable or has no extractable text");
        }
    }

    private void validateZipContainer(Path file) throws IOException {
        long expandedBytes = 0;
        int entries = 0;
        try (ZipFile zip = new ZipFile(file.toFile())) {
            var allEntries = zip.entries();
            while (allEntries.hasMoreElements()) {
                ZipEntry entry = allEntries.nextElement();
                entries++;
                long size = entry.getSize();
                long compressed = entry.getCompressedSize();
                if (entries > 10_000 || size < 0 || compressed < 0) throw tooLarge();
                expandedBytes += size;
                if (expandedBytes > MAX_EXPANDED_BYTES) throw tooLarge();
                if (size > 1_048_576 && size > compressed * MAX_COMPRESSION_RATIO) throw tooLarge();
            }
        }
    }

    private void validateFile(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            throw new DocumentParseException(HttpStatus.UNPROCESSABLE_ENTITY, "Document file is unavailable");
        }
        try {
            if (Files.size(file) > 20L * 1024 * 1024) {
                throw new DocumentParseException(HttpStatus.PAYLOAD_TOO_LARGE, "Document exceeds the input size limit");
            }
        } catch (IOException exception) {
            throw new DocumentParseException(HttpStatus.UNPROCESSABLE_ENTITY, "Document file is unavailable");
        }
    }

    private String parseWithLimits(Path file) throws IOException, TikaException {
        Metadata metadata = new Metadata();
        ParseContext context = new ParseContext();
        StringWriter output = new StringWriter(Math.min(maxExtractedCharacters, 8192));
        try (TikaInputStream input = TikaInputStream.get(file, metadata)) {
            WriteOutContentHandler body = new WriteOutContentHandler(new ToTextContentHandler(output), maxExtractedCharacters);
            SecureContentHandler secure = new SecureContentHandler(body, input);
            secure.setOutputThreshold(MAX_EXPANDED_BYTES);
            secure.setMaximumCompressionRatio(MAX_COMPRESSION_RATIO);
            secure.setMaximumDepth(MAX_XML_DEPTH);
            secure.setMaximumPackageEntryDepth(MAX_PACKAGE_ENTRY_DEPTH);
            try {
                parser.parse(input, secure, metadata, context);
            } catch (SAXException exception) {
                secure.throwIfCauseOf(exception);
                if (WriteLimitReachedException.isWriteLimitReached(exception)) throw tooLarge();
                throw new TikaException("Document parsing failed");
            }
        }
        return output.toString();
    }

    private ParsedDocument parsePdf(Path file) throws IOException {
        List<ParsedBlock> blocks = new ArrayList<>();
        int extractedCharacters = 0;
        try (var document = Loader.loadPDF(file.toFile())) {
            if (document.getNumberOfPages() > maxPdfPages) throw tooLarge();
            PDFTextStripper stripper = new PDFTextStripper();
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                StringWriter output = new StringWriter(Math.min(maxExtractedCharacters - extractedCharacters, 8192));
                try {
                    stripper.writeText(document, new BoundedWriter(output, maxExtractedCharacters - extractedCharacters));
                } catch (LimitExceededException exception) {
                    throw tooLarge();
                }
                String pageText = output.toString();
                extractedCharacters += pageText.length();
                addBlocks(blocks, pageText, page);
            }
        }
        if (blocks.isEmpty()) throw new DocumentParseException(HttpStatus.UNPROCESSABLE_ENTITY, "Document has no extractable text");
        return new ParsedDocument(blocks);
    }

    private ParsedDocument parseText(String extracted) {
        if (extracted.length() > maxExtractedCharacters) throw tooLarge();
        List<ParsedBlock> blocks = new ArrayList<>();
        addBlocks(blocks, extracted, 1);
        if (blocks.isEmpty()) throw new DocumentParseException(HttpStatus.UNPROCESSABLE_ENTITY, "Document has no extractable text");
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
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private DocumentParseException tooLarge() {
        return new DocumentParseException(HttpStatus.PAYLOAD_TOO_LARGE, "Document exceeds the extraction limit");
    }

    private static final class BoundedWriter extends java.io.Writer {
        private final StringWriter delegate;
        private final int maxCharacters;
        private int written;

        private BoundedWriter(StringWriter delegate, int maxCharacters) {
            this.delegate = delegate;
            this.maxCharacters = maxCharacters;
        }

        @Override
        public void write(char[] chars, int offset, int length) throws IOException {
            if (length > maxCharacters - written) throw new LimitExceededException();
            delegate.write(chars, offset, length);
            written += length;
        }

        @Override public void flush() { }
        @Override public void close() { }
    }

    private static final class LimitExceededException extends IOException { }
}
