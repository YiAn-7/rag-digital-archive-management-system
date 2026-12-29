package cn.edu.archive.rag.vector;

import com.google.gson.JsonObject;
import io.milvus.v2.client.ConnectConfig;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.common.DataType;
import io.milvus.v2.common.IndexParam;
import io.milvus.v2.service.collection.request.CreateCollectionReq;
import io.milvus.v2.service.collection.request.LoadCollectionReq;
import io.milvus.v2.service.vector.request.DeleteReq;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.request.UpsertReq;
import io.milvus.v2.service.vector.request.data.FloatVec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class MilvusVectorStore implements VectorStore, AutoCloseable {
    private static final String VECTOR_FIELD = "embedding";
    private volatile MilvusClientV2 client;
    private final String uri;
    private final String token;
    private final int dimensions;
    private final String collection;
    private final String modelId;
    private volatile boolean initialized;

    @Autowired
    public MilvusVectorStore(@Value("${archive.milvus.uri:http://127.0.0.1:19530}") String uri,
            @Value("${archive.milvus.token:}") String token,
            @Value("${archive.rag.embedding-dimensions:0}") int dimensions,
            @Value("${archive.milvus.collection:archive_chunks_v1}") String collection,
            @Value("${archive.rag.embedding-model:}") String modelId) {
        if (uri == null || uri.isBlank() || dimensions < 0 || collection == null || collection.isBlank()) {
            throw new IllegalArgumentException("Milvus configuration is invalid");
        }
        this.uri = uri;
        this.token = token == null ? "" : token;
        this.dimensions = dimensions;
        this.collection = collection;
        validateModelId(modelId);
        this.modelId = modelId == null ? "" : modelId;
    }

    public MilvusVectorStore(MilvusClientV2 client, int dimensions, String collection) {
        this(client, dimensions, collection, "test-model");
    }

    public MilvusVectorStore(MilvusClientV2 client, int dimensions, String collection, String modelId) {
        if (client == null || dimensions < 0 || collection == null || collection.isBlank()) {
            throw new IllegalArgumentException("Milvus configuration is invalid");
        }
        validateModelId(modelId);
        this.client = client;
        this.uri = null;
        this.token = null;
        this.dimensions = dimensions;
        this.collection = collection;
        this.modelId = modelId == null ? "" : modelId;
    }

    @Override
    public void upsert(List<VectorRecord> records) {
        if (records == null || records.isEmpty()) return;
        if (records.stream().anyMatch(record -> !modelId.equals(record.embeddingModelId()))) {
            throw new IllegalArgumentException("Embedding model does not match this Milvus collection");
        }
        ensureCollection();
        List<JsonObject> data = records.stream().map(this::toJson).toList();
        client().upsert(UpsertReq.builder().collectionName(collection).data(data).build());
    }

    @Override
    public List<VectorSearchHit> search(List<Float> queryVector, VectorSearchFilter filter, int topK) {
        if (queryVector == null || queryVector.size() != dimensions || queryVector.stream().anyMatch(v -> v == null || !Float.isFinite(v))
                || topK < 1 || topK > 100) {
            throw new IllegalArgumentException("Vector search parameters are invalid");
        }
        if (filter == null || filter.archiveIds().isEmpty()) return List.of();
        ensureCollection();
        var response = client().search(SearchReq.builder().collectionName(collection).annsField(VECTOR_FIELD)
                .data(List.of(new FloatVec(queryVector))).topK(topK).filter(modelFilter(filter))
                .outputFields(List.of("archive_id", "version_id", "chunk_index", "content", "page_number", "paragraph_start",
                        "paragraph_end", "content_hash", "embedding_model_id"))
                .metricType(IndexParam.MetricType.COSINE).build());
        if (response == null || response.getSearchResults() == null || response.getSearchResults().isEmpty()) return List.of();
        List<VectorSearchHit> results = new ArrayList<>();
        for (var hit : response.getSearchResults().get(0)) {
            Map<String, Object> fields = hit.getEntity();
            if (fields == null) continue;
            results.add(new VectorSearchHit(requiredChunkId(hit.getId()), number(fields, "archive_id").longValue(),
                    number(fields, "version_id").longValue(), number(fields, "chunk_index").intValue(),
                    requiredString(fields, "content"), number(fields, "page_number").intValue(),
                    number(fields, "paragraph_start").intValue(), number(fields, "paragraph_end").intValue(),
                    requiredString(fields, "content_hash"), requiredString(fields, "embedding_model_id"),
                    hit.getScore() == null ? 0 : hit.getScore()));
        }
        return List.copyOf(results);
    }

    @Override
    public void deleteByVersion(long versionId) {
        if (versionId < 1) throw new IllegalArgumentException("Version id must be positive");
        ensureCollection();
        client().delete(DeleteReq.builder().collectionName(collection).filter("version_id == " + versionId).build());
    }

    private synchronized void ensureCollection() {
        if (initialized) return;
        if (dimensions < 1 || modelId.isBlank()) {
            throw new IllegalStateException("Embedding model and dimensions must be configured before Milvus indexing");
        }
        MilvusClientV2 client = client();
        if (!Boolean.TRUE.equals(client.hasCollection(io.milvus.v2.service.collection.request.HasCollectionReq.builder()
                .collectionName(collection).build()))) {
            var schema = CreateCollectionReq.CollectionSchema.builder().enableDynamicField(false).fieldSchemaList(List.of(
                    field("chunk_id", DataType.VarChar, true, 256, null),
                    field("archive_id", DataType.Int64, false, null, null),
                    field("version_id", DataType.Int64, false, null, null),
                    field("chunk_index", DataType.Int32, false, null, null),
                    field("content", DataType.VarChar, false, 65_535, null),
                    field("page_number", DataType.Int32, false, null, null),
                    field("paragraph_start", DataType.Int32, false, null, null),
                    field("paragraph_end", DataType.Int32, false, null, null),
                    field("content_hash", DataType.VarChar, false, 64, null),
                    field("embedding_model_id", DataType.VarChar, false, 128, null),
                    field(VECTOR_FIELD, DataType.FloatVector, false, null, dimensions))).build();
            client.createCollection(CreateCollectionReq.builder().collectionName(collection).description(collectionDescription())
                    .collectionSchema(schema)
                    .indexParams(List.of(
                            IndexParam.builder().fieldName(VECTOR_FIELD).indexType(IndexParam.IndexType.AUTOINDEX)
                                    .metricType(IndexParam.MetricType.COSINE).build(),
                            IndexParam.builder().fieldName("archive_id").indexType(IndexParam.IndexType.INVERTED).build(),
                            IndexParam.builder().fieldName("version_id").indexType(IndexParam.IndexType.INVERTED).build()))
                    .build());
        } else {
            var existing = client.describeCollection(io.milvus.v2.service.collection.request.DescribeCollectionReq.builder()
                    .collectionName(collection).build());
            var collectionSchema = existing.getCollectionSchema();
            var vectorField = collectionSchema == null ? null : collectionSchema.getField(VECTOR_FIELD);
            if (vectorField == null || !Integer.valueOf(dimensions).equals(vectorField.getDimension())
                    || existing.getFieldNames() == null || !existing.getFieldNames().containsAll(List.of("chunk_id", "archive_id", "version_id", "chunk_index",
                            "content", "page_number", "paragraph_start", "paragraph_end", "content_hash", "embedding_model_id"))
                    || !collectionDescription().equals(existing.getDescription())) {
                throw new IllegalStateException("Milvus collection model, dimension, or schema differs; configure a new collection and rebuild vectors");
            }
        }
        client.loadCollection(LoadCollectionReq.builder().collectionName(collection).build());
        initialized = true;
    }

    private CreateCollectionReq.FieldSchema field(String name, DataType type, boolean primary, Integer maxLength, Integer dimension) {
        return CreateCollectionReq.FieldSchema.builder().name(name).dataType(type).isPrimaryKey(primary).autoID(false)
                .maxLength(maxLength).dimension(dimension).build();
    }

    private JsonObject toJson(VectorRecord record) {
        if (record.vector().size() != dimensions) throw new IllegalArgumentException("Vector dimensions differ from Milvus collection");
        if (!modelId.equals(record.embeddingModelId())) throw new IllegalArgumentException("Embedding model does not match this Milvus collection");
        JsonObject value = new JsonObject();
        value.addProperty("chunk_id", record.chunkId());
        value.addProperty("archive_id", record.archiveId());
        value.addProperty("version_id", record.versionId());
        value.addProperty("chunk_index", record.chunkIndex());
        value.addProperty("content", record.content());
        value.addProperty("page_number", record.pageNumber());
        value.addProperty("paragraph_start", record.paragraphStart());
        value.addProperty("paragraph_end", record.paragraphEnd());
        value.addProperty("content_hash", record.contentHash());
        value.addProperty("embedding_model_id", record.embeddingModelId());
        var vector = new com.google.gson.JsonArray();
        record.vector().forEach(vector::add);
        value.add(VECTOR_FIELD, vector);
        return value;
    }

    private Number number(Map<String, Object> fields, String key) {
        Object value = fields.get(key);
        if (!(value instanceof Number number)) throw new IllegalStateException("Milvus result is missing " + key);
        return number;
    }

    private String requiredString(Map<String, Object> fields, String key) {
        Object value = fields.get(key);
        if (!(value instanceof String string) || string.isBlank()) {
            throw new IllegalStateException("Milvus result is missing " + key);
        }
        return string;
    }

    private String requiredChunkId(Object value) {
        if (!(value instanceof String id) || id.isBlank()) throw new IllegalStateException("Milvus result is missing chunk id");
        return id;
    }

    private String modelFilter(VectorSearchFilter filter) {
        return filter.toMilvusExpression() + " and embedding_model_id == \"" + modelId + "\"";
    }

    private String collectionDescription() {
        return "embeddingModel=" + modelId + ";dimensions=" + dimensions;
    }

    private void validateModelId(String value) {
        if (value != null && !value.isBlank() && !value.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new IllegalArgumentException("Embedding model identifier contains unsupported characters");
        }
    }

    private MilvusClientV2 client() {
        MilvusClientV2 current = client;
        if (current != null) return current;
        synchronized (this) {
            if (client == null) {
                client = new MilvusClientV2(ConnectConfig.builder().uri(uri).token(token)
                        .connectTimeoutMs(3_000).rpcDeadlineMs(10_000).build());
            }
            return client;
        }
    }

    @Override public void close() { if (client != null) client.close(); }
}
