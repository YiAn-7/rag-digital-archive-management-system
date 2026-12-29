package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.edu.archive.rag.vector.MilvusVectorStore;
import cn.edu.archive.rag.vector.VectorRecord;
import cn.edu.archive.rag.vector.VectorSearchFilter;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.service.collection.request.CreateCollectionReq;
import io.milvus.v2.service.collection.request.LoadCollectionReq;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.collection.request.DescribeCollectionReq;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.request.UpsertReq;
import io.milvus.v2.service.vector.response.SearchResp;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class MilvusVectorStoreTest {
    @Test
    void createsDimensionedCollectionAndUpsertsContentAndMetadata() {
        MilvusClientV2 client = mock(MilvusClientV2.class);
        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(false);
        var store = new MilvusVectorStore(client, 2, "archive_chunks_test");

        store.upsert(List.of(new VectorRecord("21-0-hash", 7, 21, 0, "retention period", 2, 3, 3,
                "hash", "test-model", List.of(0.1f, 0.2f))));

        var create = ArgumentCaptor.forClass(CreateCollectionReq.class);
        verify(client).createCollection(create.capture());
        var fields = create.getValue().getCollectionSchema().getFieldSchemaList();
        assertThat(fields).extracting(field -> field.getName()).contains("content", "archive_id", "version_id", "embedding");
        assertThat(fields.stream().filter(field -> field.getName().equals("embedding")).findFirst().orElseThrow().getDimension())
                .isEqualTo(2);
        var upsert = ArgumentCaptor.forClass(UpsertReq.class);
        verify(client).upsert(upsert.capture());
        assertThat(upsert.getValue().getData()).singleElement().satisfies(row -> {
            assertThat(row.get("content").getAsString()).isEqualTo("retention period");
            assertThat(row.get("embedding").getAsJsonArray()).hasSize(2);
        });
        verify(client).loadCollection(any(LoadCollectionReq.class));
    }

    @Test
    void filtersSearchAndMapsMetadataWithoutReturningUnscopedResults() {
        MilvusClientV2 client = mock(MilvusClientV2.class);
        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(false);
        when(client.search(any(SearchReq.class))).thenReturn(SearchResp.builder().searchResults(List.of(List.of(
                SearchResp.SearchResult.builder().id("21-0-hash").score(0.9f).entity(Map.of(
                        "archive_id", 7L, "version_id", 21L, "chunk_index", 0, "content", "retention period",
                        "page_number", 2, "paragraph_start", 3, "paragraph_end", 3, "content_hash", "hash",
                        "embedding_model_id", "test-model")).build()))).build());
        var store = new MilvusVectorStore(client, 2, "archive_chunks_test");

        var hits = store.search(List.of(0.1f, 0.2f), new VectorSearchFilter(List.of(7L), 21L), 5);

        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).content()).isEqualTo("retention period");
        assertThat(hits.get(0).score()).isEqualTo(0.9f);
        var request = ArgumentCaptor.forClass(SearchReq.class);
        verify(client).search(request.capture());
        assertThat(request.getValue().getFilter())
                .isEqualTo("archive_id in [7] and version_id == 21 and embedding_model_id == \"test-model\"");
        assertThat(store.search(List.of(0.1f, 0.2f), new VectorSearchFilter(List.of(), null), 5)).isEmpty();
        verify(client, org.mockito.Mockito.times(1)).search(any(SearchReq.class));
    }

    @Test
    void rejectsExistingCollectionWithDifferentDimensionsAndInvalidRequests() {
        MilvusClientV2 client = mock(MilvusClientV2.class);
        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(true);
        var schema = CreateCollectionReq.CollectionSchema.builder().fieldSchemaList(List.of(
                CreateCollectionReq.FieldSchema.builder().name("embedding").dataType(io.milvus.v2.common.DataType.FloatVector)
                        .dimension(3).build())).build();
        when(client.describeCollection(any(DescribeCollectionReq.class))).thenReturn(
                io.milvus.v2.service.collection.response.DescribeCollectionResp.builder().collectionSchema(schema)
                        .description("embeddingModel=test-model;dimensions=2").build());
        var store = new MilvusVectorStore(client, 2, "archive_chunks_test");
        assertThatThrownBy(() -> store.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 3))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("dimension");
        assertThatThrownBy(() -> store.search(List.of(1f), new VectorSearchFilter(List.of(7L), null), 3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> store.deleteByVersion(0)).isInstanceOf(IllegalArgumentException.class);
        verify(client, never()).upsert(any(UpsertReq.class));
    }

    @Test
    void skipsEmptyWritesAndRejectsInvalidQueriesAndVectorDimensions() {
        MilvusClientV2 client = mock(MilvusClientV2.class);
        var store = new MilvusVectorStore(client, 2, "archive_chunks_test");
        store.upsert(List.of());
        assertThatThrownBy(() -> store.upsert(List.of(new VectorRecord("id", 7, 21, 0, "text", 1, 1, 1,
                "hash", "test-model", List.of(1f))))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("dimensions");
        assertThatThrownBy(() -> store.search(null, new VectorSearchFilter(List.of(7L), null), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> store.search(List.of(1f, Float.NaN), new VectorSearchFilter(List.of(7L), null), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> store.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> store.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 101))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(store.search(List.of(1f, 2f), null, 5)).isEmpty();
        verify(client, never()).upsert(any(UpsertReq.class));
    }

    @Test
    void loadsExistingCompatibleCollectionAndReturnsNoHitsForEmptyOrMissingEntities() {
        MilvusClientV2 client = mock(MilvusClientV2.class);
        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(true);
        var fields = List.of("chunk_id", "archive_id", "version_id", "chunk_index", "content", "page_number",
                "paragraph_start", "paragraph_end", "content_hash", "embedding_model_id", "embedding");
        var schema = CreateCollectionReq.CollectionSchema.builder().fieldSchemaList(List.of(
                CreateCollectionReq.FieldSchema.builder().name("embedding").dataType(io.milvus.v2.common.DataType.FloatVector)
                        .dimension(2).build())).build();
        when(client.describeCollection(any(DescribeCollectionReq.class))).thenReturn(
                io.milvus.v2.service.collection.response.DescribeCollectionResp.builder()
                        .collectionSchema(schema).fieldNames(fields).description("embeddingModel=test-model;dimensions=2").build());
        when(client.search(any(SearchReq.class))).thenReturn(SearchResp.builder().searchResults(List.of()).build());
        var store = new MilvusVectorStore(client, 2, "archive_chunks_test");

        assertThat(store.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 3)).isEmpty();
        assertThat(store.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 3)).isEmpty();
        verify(client).loadCollection(any(LoadCollectionReq.class));
        verify(client, org.mockito.Mockito.times(2)).search(any(SearchReq.class));
    }

    @Test
    void deletesVersionVectorsAndClosesLazyClientOnlyWhenCreated() {
        MilvusClientV2 client = mock(MilvusClientV2.class);
        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(false);
        var store = new MilvusVectorStore(client, 2, "archive_chunks_test");
        store.deleteByVersion(21);
        verify(client).delete(any(io.milvus.v2.service.vector.request.DeleteReq.class));
        store.close();
        verify(client).close();

        var lazy = new MilvusVectorStore("http://127.0.0.1:1", "", 2, "unused_collection", "test-model");
        lazy.close();
    }

    @Test
    void ignoresSearchRowsWithoutEntityPayload() {
        MilvusClientV2 client = mock(MilvusClientV2.class);
        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(false);
        when(client.search(any(SearchReq.class))).thenReturn(SearchResp.builder().searchResults(List.of(List.of(
                SearchResp.SearchResult.builder().id("chunk-id").score(0.5f).build()))).build());
        var store = new MilvusVectorStore(client, 2, "archive_chunks_test");

        assertThat(store.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 5)).isEmpty();
    }

    @Test
    void refusesWrongModelWritesAndCollectionReuseAcrossModels() {
        MilvusClientV2 client = mock(MilvusClientV2.class);
        var store = new MilvusVectorStore(client, 2, "archive_chunks_test", "text-embedding-v3");
        assertThatThrownBy(() -> store.upsert(List.of(new VectorRecord("id", 7, 21, 0, "text", 1, 1, 1,
                "hash", "another-model", List.of(1f, 2f))))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("model");
        assertThatThrownBy(() -> new MilvusVectorStore("http://127.0.0.1:1", "", 2, "collection", "bad\"model"))
                .isInstanceOf(IllegalArgumentException.class);

        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(true);
        var schema = CreateCollectionReq.CollectionSchema.builder().fieldSchemaList(List.of(
                CreateCollectionReq.FieldSchema.builder().name("embedding").dataType(io.milvus.v2.common.DataType.FloatVector)
                        .dimension(2).build())).build();
        var fields = List.of("chunk_id", "archive_id", "version_id", "chunk_index", "content", "page_number",
                "paragraph_start", "paragraph_end", "content_hash", "embedding_model_id", "embedding");
        when(client.describeCollection(any(DescribeCollectionReq.class))).thenReturn(
                io.milvus.v2.service.collection.response.DescribeCollectionResp.builder()
                        .collectionSchema(schema).fieldNames(fields).description("embeddingModel=another-model;dimensions=2").build());
        var switching = new MilvusVectorStore(client, 2, "archive_chunks_test", "text-embedding-v3");
        assertThatThrownBy(() -> switching.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 5))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("model");
    }

    @Test
    void handlesNullResponsesAndRejectsMalformedSearchRowsAndConfiguration() {
        assertThatThrownBy(() -> new MilvusVectorStore("", "", 2, "collection", "model"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MilvusVectorStore("http://localhost:19530", "", -1, "collection", "model"))
                .isInstanceOf(IllegalArgumentException.class);

        MilvusClientV2 client = mock(MilvusClientV2.class);
        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(false);
        when(client.search(any(SearchReq.class))).thenReturn(null);
        var store = new MilvusVectorStore(client, 2, "archive_chunks_test");
        assertThat(store.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 5)).isEmpty();
        store.upsert(null);

        when(client.search(any(SearchReq.class))).thenReturn(SearchResp.builder().searchResults(List.of(List.of(
                SearchResp.SearchResult.builder().id(" ").score(0.8f).entity(Map.of()).build()))).build());
        assertThatThrownBy(() -> store.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 5))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("chunk id");

        when(client.search(any(SearchReq.class))).thenReturn(SearchResp.builder().searchResults(List.of(List.of(
                SearchResp.SearchResult.builder().id("chunk-id").score(0.8f).entity(Map.of()).build()))).build());
        assertThatThrownBy(() -> store.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 5))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("archive_id");
    }

    @Test
    void rejectsMissingCollectionSchemaAndMapsNullScoreToZero() {
        MilvusClientV2 incompleteSchemaClient = mock(MilvusClientV2.class);
        when(incompleteSchemaClient.hasCollection(any(HasCollectionReq.class))).thenReturn(true);
        when(incompleteSchemaClient.describeCollection(any(DescribeCollectionReq.class))).thenReturn(
                io.milvus.v2.service.collection.response.DescribeCollectionResp.builder().build());
        var incomplete = new MilvusVectorStore(incompleteSchemaClient, 2, "archive_chunks_test");
        assertThatThrownBy(() -> incomplete.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 5))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("schema");

        MilvusClientV2 client = mock(MilvusClientV2.class);
        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(false);
        when(client.search(any(SearchReq.class))).thenReturn(SearchResp.builder().searchResults(List.of(List.of(
                SearchResp.SearchResult.builder().id("chunk-id").entity(Map.of(
                        "archive_id", 7L, "version_id", 21L, "chunk_index", 0, "content", "content",
                        "page_number", 1, "paragraph_start", 1, "paragraph_end", 1,
                        "content_hash", "hash", "embedding_model_id", "test-model")).build()))).build());
        var store = new MilvusVectorStore(client, 2, "archive_chunks_test");
        assertThat(store.search(List.of(1f, 2f), new VectorSearchFilter(List.of(7L), null), 5).get(0).score()).isZero();
    }
}
