package cn.edu.archive.rag;

import cn.edu.archive.rag.parse.TikaDocumentParser;
import cn.edu.archive.rag.parse.ParsedBlock;
import cn.edu.archive.rag.parse.ParsedDocument;
import java.nio.file.Files;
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
        assertThatThrownBy(() -> parser.parse(fixtures.scannedPdf())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> parser.parse(fixtures.malformedDocx())).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void rejectsUnsupportedMissingAndEmptyDocuments() throws Exception {
        try (var fixtures = new DocumentFixtureFactory()) {
            var parser = new TikaDocumentParser();
            var unsupported = Files.createTempFile(fixtures.root(), "notes", ".bin");
            var empty = Files.createTempFile(fixtures.root(), "empty", ".txt");
            assertThatThrownBy(() -> parser.parse(unsupported)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> parser.parse(empty)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> parser.parse(fixtures.root().resolve("missing.txt"))).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void validatesParsedBlockAndCopiesParsedDocumentBlocks() {
        assertThatThrownBy(() -> new ParsedBlock(" ", 1, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ParsedBlock("text", 0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ParsedBlock("text", 1, 0)).isInstanceOf(IllegalArgumentException.class);
        var input = new java.util.ArrayList<ParsedBlock>();
        input.add(new ParsedBlock("text", 1, 1));
        var document = new ParsedDocument(input);
        input.clear();
        assertThat(document.blocks()).hasSize(1);
    }
}
