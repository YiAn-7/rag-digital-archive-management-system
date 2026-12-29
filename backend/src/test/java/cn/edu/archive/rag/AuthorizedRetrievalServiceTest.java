package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.edu.archive.loan.service.ArchiveAccessService;
import cn.edu.archive.rag.embedding.EmbeddingClient;
import cn.edu.archive.rag.retrieval.AuthorizedRetrievalService;
import cn.edu.archive.rag.retrieval.RetrievalFilter;
import cn.edu.archive.rag.vector.VectorSearchFilter;
import cn.edu.archive.rag.vector.VectorSearchHit;
import cn.edu.archive.rag.vector.VectorStore;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AuthorizedRetrievalServiceTest {
    private final ArchiveAccessService access = mock(ArchiveAccessService.class);
    private final EmbeddingClient embeddings = mock(EmbeddingClient.class);
    private final VectorStore vectors = mock(VectorStore.class);
    private final AuthorizedRetrievalService retrieval = new AuthorizedRetrievalService(access, embeddings, vectors, 5);

    @Test
    void filtersByAuthorizedArchiveVersionPairsAndRechecksEveryMilvusHit() {
        when(access.authorizedVersions(eq(101L), eq(null), any())).thenReturn(List.of(
                new ArchiveAccessService.AuthorizedVersion(1, 11, "Current one", "v3"),
                new ArchiveAccessService.AuthorizedVersion(2, 22, "Current two", "v4")));
        when(embeddings.embed(List.of("what is retained?"))).thenReturn(List.of(new float[] {0.2f, 0.3f}));
        when(vectors.search(any(), any(), eq(5))).thenReturn(List.of(
                hit("allowed", 1, 11, 0.9f), hit("other archive", 99, 999, 0.99f),
                hit("stale version", 1, 10, 0.98f), hit("revoked during request", 2, 22, 0.8f)));
        when(access.canRead(eq(101L), eq(1L), eq(11L), any())).thenReturn(new ArchiveAccessService.AccessDecision(true, "GRANTED"));
        when(access.canRead(eq(101L), eq(2L), eq(22L), any())).thenReturn(new ArchiveAccessService.AccessDecision(false, "NO_ACTIVE_GRANT"));

        var result = retrieval.retrieve(101, "what is retained?", new RetrievalFilter(null, null));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).hit().chunkId()).isEqualTo("allowed");
        assertThat(result.get(0).archiveName()).isEqualTo("Current one");
        var filter = ArgumentCaptor.forClass(VectorSearchFilter.class);
        verify(vectors).search(any(), filter.capture(), eq(5));
        assertThat(filter.getValue().toMilvusExpression()).isEqualTo(
                "(archive_id == 1 and version_id == 11) or (archive_id == 2 and version_id == 22)");
        verify(access, never()).canRead(eq(101L), eq(99L), any(), any());
        verify(access, never()).canRead(eq(101L), eq(1L), eq(10L), any());
    }

    @Test
    void appliesRequestedArchiveAndVersionBeforeEmbedding() {
        when(access.authorizedVersions(eq(101L), eq(22L), any())).thenReturn(List.of(
                new ArchiveAccessService.AuthorizedVersion(2, 22, "Archive", "v2"),
                new ArchiveAccessService.AuthorizedVersion(3, 22, "Other", "v2")));
        when(embeddings.embed(List.of("question"))).thenReturn(List.of(new float[] {0.1f}));
        when(vectors.search(any(), any(), eq(5))).thenReturn(List.of(hit("selected", 3, 22, 0.7f)));
        when(access.canRead(eq(101L), eq(3L), eq(22L), any())).thenReturn(new ArchiveAccessService.AccessDecision(true, "GRANTED"));

        var result = retrieval.retrieve(101, "question", new RetrievalFilter(List.of(3L), 22L));

        assertThat(result).extracting(item -> item.hit().chunkId()).containsExactly("selected");
        var filter = ArgumentCaptor.forClass(VectorSearchFilter.class);
        verify(vectors).search(any(), filter.capture(), eq(5));
        assertThat(filter.getValue().toMilvusExpression()).isEqualTo("archive_id in [3] and version_id == 22");
    }

    @Test
    void doesNotCallEmbeddingOrMilvusWithoutAnActiveGrantOrRequestedScope() {
        when(access.authorizedVersions(eq(101L), eq(null), any())).thenReturn(List.of());
        assertThat(retrieval.retrieve(101, "question", new RetrievalFilter(null, null))).isEmpty();
        when(access.authorizedVersions(eq(101L), eq(null), any())).thenReturn(List.of(
                new ArchiveAccessService.AuthorizedVersion(1, 11, "Archive", "v1")));
        assertThat(retrieval.retrieve(101, "question", new RetrievalFilter(List.of(), null))).isEmpty();
        assertThat(retrieval.retrieve(101, "question", new RetrievalFilter(List.of(99L), null))).isEmpty();
        verify(embeddings, never()).embed(any());
        verify(vectors, never()).search(any(), any(), anyInt());
    }

    @Test
    void rejectsInvalidQuestionAndEmbeddingResponses() {
        assertThatThrownBy(() -> retrieval.retrieve(0, "question", new RetrievalFilter(null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> retrieval.retrieve(101, " ", new RetrievalFilter(null, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> retrieval.retrieve(101, "question", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RetrievalFilter(List.of(1L, 1L), 0L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuthorizedRetrievalService(access, embeddings, vectors, 0))
                .isInstanceOf(IllegalArgumentException.class);
        when(access.authorizedVersions(eq(101L), eq(null), any())).thenReturn(List.of(
                new ArchiveAccessService.AuthorizedVersion(1, 11, "Archive", "v1")));
        when(embeddings.embed(any())).thenReturn(List.of(new float[] {Float.NaN}));
        assertUnavailable(() -> retrieval.retrieve(101, "question", new RetrievalFilter(null, null)));
        when(embeddings.embed(any())).thenReturn(List.of(new float[0]));
        assertUnavailable(() -> retrieval.retrieve(101, "question", new RetrievalFilter(null, null)));
        when(embeddings.embed(any())).thenReturn(null);
        assertUnavailable(() -> retrieval.retrieve(101, "question", new RetrievalFilter(null, null)));
        org.mockito.Mockito.doReturn(List.of(new float[] {0.2f})).when(embeddings).embed(any());
        when(vectors.search(any(), any(), anyInt())).thenReturn(null);
        assertUnavailable(() -> retrieval.retrieve(101, "question", new RetrievalFilter(null, null)));
        when(vectors.search(any(), any(), anyInt())).thenReturn(java.util.Arrays.asList((VectorSearchHit) null));
        assertThat(retrieval.retrieve(101, "question", new RetrievalFilter(null, null))).isEmpty();
    }

    @Test
    void providerExceptionsBecomeSanitizedUnavailableResponses() {
        when(access.authorizedVersions(eq(101L), eq(null), any())).thenReturn(List.of(
                new ArchiveAccessService.AuthorizedVersion(1, 11, "Archive", "v1")));
        when(embeddings.embed(any())).thenThrow(new IllegalStateException("secret provider body"));
        assertUnavailable(() -> retrieval.retrieve(101, "question", new RetrievalFilter(null, null)));
        org.mockito.Mockito.doReturn(List.of(new float[] {0.2f})).when(embeddings).embed(any());
        when(vectors.search(any(), any(), anyInt())).thenThrow(new IllegalStateException("private Milvus details"));
        assertUnavailable(() -> retrieval.retrieve(101, "question", new RetrievalFilter(null, null)));
    }

    private VectorSearchHit hit(String id, long archiveId, long versionId, float score) {
        return new VectorSearchHit(id, archiveId, versionId, 0, "evidence", 1, 1, 1, "hash", "model", score);
    }

    private void assertUnavailable(org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> assertThat(((ResponseStatusException) exception).getStatusCode())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE))
                .hasMessageNotContaining("secret provider body").hasMessageNotContaining("private Milvus details");
    }
}
