package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cn.edu.archive.rag.api.AskRequest;
import cn.edu.archive.rag.api.AskResponse;
import cn.edu.archive.rag.answer.CitationAssembler;
import cn.edu.archive.rag.retrieval.RetrievalFilter;
import cn.edu.archive.rag.retrieval.RetrievedEvidence;
import cn.edu.archive.rag.vector.VectorSearchFilter;
import org.junit.jupiter.api.Test;

class RagRequestValidationTest {
    @Test
    void normalizesOptionalArchiveFiltersAndRejectsMalformedIds() {
        assertThat(new AskRequest("question", null, null).archiveIds()).isNull();
        assertThat(new AskRequest("question", java.util.List.of(3L, 2L, 3L), 4L).archiveIds()).containsExactly(2L, 3L);
        assertThat(new AskRequest("question", java.util.List.of(), null).archiveIds()).isEmpty();
        assertThatThrownBy(() -> new AskRequest("question", java.util.Arrays.asList(1L, null), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AskRequest("question", java.util.List.of(0L), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AskRequest("question", null, 0L)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validatesRetrievalScopeLimitAndVectorScopeNulls() {
        assertThatThrownBy(() -> new RetrievalFilter(java.util.List.of(0L), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RetrievalFilter(java.util.Arrays.asList(1L, null), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RetrievalFilter(java.util.List.of(1L), -1L)).isInstanceOf(IllegalArgumentException.class);
        var tooMany = java.util.stream.LongStream.rangeClosed(1, 51).boxed().toList();
        assertThatThrownBy(() -> new RetrievalFilter(tooMany, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VectorSearchFilter.scoped(java.util.Collections.singletonList(null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void copiesOptionalCitationAndResponseLists() {
        assertThat(new AskResponse("answer", true, null, "trace").citations()).isEmpty();
        assertThatThrownBy(() -> new AskResponse("answer", false, java.util.Arrays.asList(null), "trace"))
                .isInstanceOf(NullPointerException.class);
        assertThat(new CitationAssembler().assemble(null)).isEmpty();
        assertThatThrownBy(() -> new RetrievedEvidence(null, "Archive", "v1")).isInstanceOf(IllegalArgumentException.class);
        var hit = new cn.edu.archive.rag.vector.VectorSearchHit("id", 1, 1, 0, "text", 1, 1, 1, "hash", "model", 0.5f);
        assertThatThrownBy(() -> new RetrievedEvidence(
                hit,
                " ", "v1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RetrievedEvidence(hit, "Archive", " ")).isInstanceOf(IllegalArgumentException.class);
    }
}
