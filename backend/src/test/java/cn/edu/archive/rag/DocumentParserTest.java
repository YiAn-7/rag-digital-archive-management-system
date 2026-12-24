package cn.edu.archive.rag;

import cn.edu.archive.rag.parse.TikaDocumentParser;
import cn.edu.archive.rag.parse.ParsedBlock;
import cn.edu.archive.rag.parse.ParsedDocument;
import java.nio.file.Files;
import org.springframework.http.HttpStatus;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentParserTest {
    @Test
    void parsesGeneratedTextFormatsWithOneBasedLocations() throws Exception {
        try (var fixtures = new DocumentFixtureFactory()) {
        var parser = new TikaDocumentParser();
        for (var document : fixtures.textDocuments()) {
            var parsed = parser.parse(document);
            assertThat(parsed.blocks()).isNotEmpty().allSatisfy(block -> {
                assertThat(block.text()).isNotBlank();
                assertThat(block.pageNumber()).isPositive();
                assertThat(block.paragraphNumber()).isPositive();
            });
        }
        assertThat(parser.parse(fixtures.twoPagePdf()).blocks()).extracting(block -> block.pageNumber()).contains(1, 2);
        }
    }

    @Test
    void rejectsPdfWithoutExtractableTextAndMalformedInput() throws Exception {
        try (var fixtures = new DocumentFixtureFactory()) {
        var parser = new TikaDocumentParser();
        assertThatThrownBy(() -> parser.parse(fixtures.scannedPdf())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() -> parser.parse(fixtures.malformedDocx())).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        }
    }

    @Test
    void rejectsUnsupportedMissingAndEmptyDocuments() throws Exception {
        try (var fixtures = new DocumentFixtureFactory()) {
            var parser = new TikaDocumentParser();
            var unsupported = Files.createTempFile(fixtures.root(), "notes", ".bin");
            var empty = Files.createTempFile(fixtures.root(), "empty", ".txt");
            var mismatched = fixtures.root().resolve("content.txt");
            Files.writeString(mismatched, "%PDF-1.4\nnot a text document");
            assertThatThrownBy(() -> parser.parse(unsupported)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
            assertThatThrownBy(() -> parser.parse(empty)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
            assertThatThrownBy(() -> parser.parse(mismatched)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
            assertThatThrownBy(() -> parser.parse(fixtures.root().resolve("missing.txt"))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        }
    }

    @Test
    void validatesParsedBlockAndCopiesParsedDocumentBlocks() {
        assertThatThrownBy(() -> new ParsedBlock(" ", 1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ParsedBlock(null, 1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ParsedBlock("text", 0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ParsedBlock("text", 1, 0)).isInstanceOf(IllegalArgumentException.class);
        var input = new java.util.ArrayList<ParsedBlock>();
        input.add(new ParsedBlock("text", 1, 1));
        var document = new ParsedDocument(input);
        input.clear();
        assertThat(document.blocks()).hasSize(1);
    }

    @Test
    void rejectsTextAndPdfBeyondConfiguredResourceLimits() throws Exception {
        try (var fixtures = new DocumentFixtureFactory()) {
            var text = fixtures.root().resolve("large.txt");
            Files.writeString(text, "x".repeat(101));
            var parser = new TikaDocumentParser(100, 1);
            assertThatThrownBy(() -> parser.parse(text))
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                    .satisfies(error -> assertThat(((org.springframework.web.server.ResponseStatusException) error).getStatusCode())
                            .isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
            assertThatThrownBy(() -> parser.parse(fixtures.twoPagePdf()))
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                    .satisfies(error -> assertThat(((org.springframework.web.server.ResponseStatusException) error).getStatusCode())
                            .isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
        }
    }

    @Test
    void rejectsHighlyCompressedDocxWithinACompactFixture() throws Exception {
        try (var fixtures = new DocumentFixtureFactory()) {
            var parser = new TikaDocumentParser(3_000_000, 10);
            assertThat(Files.size(fixtures.compressedDocx())).isLessThan(10_000);
            assertThatThrownBy(() -> parser.parse(fixtures.root().resolve("compressed.docx")))
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                    .satisfies(error -> assertThat(((org.springframework.web.server.ResponseStatusException) error).getStatusCode())
                            .isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
        }
    }

    @Test
    void rejectsInvalidLimitsOversizedInputAndMalformedZipContainer() throws Exception {
        assertThatThrownBy(() -> new TikaDocumentParser(0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TikaDocumentParser(1, 0)).isInstanceOf(IllegalArgumentException.class);
        try (var fixtures = new DocumentFixtureFactory()) {
            var oversized = Files.createTempFile(fixtures.root(), "oversized", ".txt");
            try (var file = new java.io.RandomAccessFile(oversized.toFile(), "rw")) {
                file.setLength(20L * 1024 * 1024 + 1);
            }
            assertThatThrownBy(() -> new TikaDocumentParser().parse(oversized))
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                    .satisfies(error -> assertThat(((org.springframework.web.server.ResponseStatusException) error).getStatusCode())
                            .isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
            var malformedZip = fixtures.root().resolve("broken.docx");
            Files.writeString(malformedZip, "PK broken");
            assertThatThrownBy(() -> new TikaDocumentParser().parse(malformedZip))
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                    .satisfies(error -> assertThat(((org.springframework.web.server.ResponseStatusException) error).getStatusCode())
                            .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
        }
    }
}
