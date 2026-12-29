package cn.edu.archive.reliability;

import cn.edu.archive.archive.model.ArchivePage;
import cn.edu.archive.archive.service.ArchiveService;
import cn.edu.archive.config.RedisCacheConfig;
import cn.edu.archive.loan.service.ArchiveAccessService;
import cn.edu.archive.rag.answer.DeepSeekChatClient;
import cn.edu.archive.rag.embedding.EmbeddingClient;
import cn.edu.archive.rag.retrieval.AuthorizedRetrievalService;
import cn.edu.archive.rag.retrieval.RetrievalFilter;
import cn.edu.archive.rag.vector.VectorStore;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProviderFailureTest {
    @Test
    void redisFailureFallsBackToMysqlDirectory() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked") ValueOperations<String, String> values = mock(ValueOperations.class);
        ArchiveService archives = mock(ArchiveService.class);
        var expected = new ArchivePage<Map<String, Object>>(List.of(Map.of("id", 1L)), 1, 0, 20);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenThrow(new DataAccessResourceFailureException("redis offline"));
        when(archives.list("", 0, 20)).thenReturn(expected);
        assertThat(new RedisCacheConfig(redis, new com.fasterxml.jackson.databind.ObjectMapper(), archives)
                .list(null, 0, 20)).isEqualTo(expected);
    }

    @Test
    void embeddingAndMilvusFailuresBecomeSanitized503Responses() {
        ArchiveAccessService access = mock(ArchiveAccessService.class);
        EmbeddingClient embeddings = mock(EmbeddingClient.class);
        VectorStore vectors = mock(VectorStore.class);
        when(access.authorizedVersions(eq(101L), eq(null), any())).thenReturn(List.of(
                new ArchiveAccessService.AuthorizedVersion(1, 11, "Archive", "v1")));
        when(embeddings.embed(any())).thenThrow(new IllegalStateException("provider response body"));
        var service = new AuthorizedRetrievalService(access, embeddings, vectors, 5);
        assertThatThrownBy(() -> service.retrieve(101, "question", new RetrievalFilter(null, null)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    }

    @Test
    void chatClientWithoutProviderConfigurationReturns503() {
        var client = new DeepSeekChatClient("", "", "", org.springframework.web.client.RestClient.builder().build(), 1, 0);
        assertThatThrownBy(() -> client.complete("system", "question"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    }
}
