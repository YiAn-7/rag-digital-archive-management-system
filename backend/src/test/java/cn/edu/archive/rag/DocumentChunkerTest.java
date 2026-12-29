package cn.edu.archive.rag;

import cn.edu.archive.rag.chunk.DocumentChunker;
import cn.edu.archive.rag.parse.ParsedBlock;
import cn.edu.archive.rag.parse.ParsedDocument;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentChunkerTest {
    @Test
    void groupsParagraphsThenSplitsLongUnicodeTextWithoutBreakingCodePoints() {
        var chunker = new DocumentChunker(7, 1);
        var result = chunker.chunk(new ParsedDocument(java.util.List.of(
                new ParsedBlock("甲乙", 1, 1), new ParsedBlock("丙丁戊", 1, 2), new ParsedBlock("🙂🙃😉😊", 2, 3))));

        assertThat(result).extracting(chunk -> chunk.text()).containsExactly("甲乙 丙丁戊", "🙂🙃😉😊");
        assertThat(result).extracting(chunk -> chunk.chunkIndex()).containsExactly(0, 1);
        assertThat(result).extracting(chunk -> chunk.pageNumber()).containsExactly(1, 2);
        assertThat(result.get(0).paragraphStart()).isEqualTo(1);
        assertThat(result.get(0).paragraphEnd()).isEqualTo(2);
        assertThat(result.get(1).paragraphStart()).isEqualTo(3);
        assertThat(result.get(1).paragraphEnd()).isEqualTo(3);
        assertThat(result).allSatisfy(chunk -> assertThat(chunk.contentHash()).matches("[a-f0-9]{64}"));
    }

    @Test
    void rejectsInvalidChunkSettings() {
        assertThatThrownBy(() -> new DocumentChunker(0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DocumentChunker(4, 4)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resetsOverlapAtPageBoundaryAndSplitsLongParagraphByCodePoint() {
        var chunker = new DocumentChunker(5, 1);
        var chunks = chunker.chunk(new ParsedDocument(java.util.List.of(
                new ParsedBlock("abcdef", 1, 1), new ParsedBlock("第二页", 2, 2))));

        assertThat(chunks).extracting(chunk -> chunk.text()).containsExactly("abcde", "ef", "第二页");
        assertThat(chunks).extracting(chunk -> chunk.pageNumber()).containsExactly(1, 1, 2);
        assertThat(chunks).extracting(chunk -> chunk.paragraphStart()).containsExactly(1, 1, 2);
        assertThat(chunks.get(1).contentHash()).isEqualTo("4ca669ac3713d1f4aea07dae8dcc0d1c9867d27ea82a3ba4e6158a42206f959b");
    }

    @Test
    void returnsNoChunksForEmptyDocumentsAndSupportsZeroOverlap() {
        assertThat(new DocumentChunker(5, 0).chunk(new ParsedDocument(java.util.List.of()))).isEmpty();
        var chunks = new DocumentChunker(5, 0).chunk(new ParsedDocument(java.util.List.of(
                new ParsedBlock("甲乙", 1, 1), new ParsedBlock("丙丁戊己", 1, 2))));
        assertThat(chunks).extracting(chunk -> chunk.text()).containsExactly("甲乙", "丙丁戊己");
    }

    @Test
    void retainsOnlyTheConfiguredUnicodeTailAcrossParagraphs() {
        var chunks = new DocumentChunker(8, 3).chunk(new ParsedDocument(java.util.List.of(
                new ParsedBlock("甲乙丙", 1, 1), new ParsedBlock("丁戊己", 1, 2),
                new ParsedBlock("🙂🙃😉😊😎🤩", 1, 3))));
        assertThat(chunks).extracting(chunk -> chunk.text()).containsExactly("甲乙丙 丁戊己", "己 🙂🙃😉😊😎🤩");
        assertThat(chunks.get(1).paragraphStart()).isEqualTo(2);
        assertThat(chunks.get(1).paragraphEnd()).isEqualTo(3);
    }

    @Test
    void keepsChunksWithinMaximumAfterOverlapPrecedesANewParagraph() {
        var chunker = new DocumentChunker(10, 3);
        var chunks = chunker.chunk(new ParsedDocument(java.util.List.of(
                new ParsedBlock("abcdefgh", 1, 1),
                new ParsedBlock("ijkl", 1, 2),
                new ParsedBlock("mnopqrst", 1, 3))));

        assertThat(chunks).extracting(chunk -> chunk.text()).containsExactly("abcdefgh", "fgh ijkl", "l mnopqrst");
        assertThat(chunks).allSatisfy(chunk ->
                assertThat(chunk.text().codePointCount(0, chunk.text().length())).isLessThanOrEqualTo(10));
    }

    @Test
    void countsParagraphSeparatorsInsideOverlapBudget() {
        var chunker = new DocumentChunker(10, 4);
        var chunks = chunker.chunk(new ParsedDocument(java.util.List.of(
                new ParsedBlock("abc", 1, 1),
                new ParsedBlock("def", 1, 2),
                new ParsedBlock("ghijk", 1, 3))));

        assertThat(chunks).extracting(chunk -> chunk.text()).containsExactly("abc def", "def ghijk");
        assertThat(chunks).allSatisfy(chunk ->
                assertThat(chunk.text().codePointCount(0, chunk.text().length())).isLessThanOrEqualTo(10));
    }
}
