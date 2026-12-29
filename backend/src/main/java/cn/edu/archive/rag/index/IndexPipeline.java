package cn.edu.archive.rag.index;

import cn.edu.archive.rag.chunk.DocumentChunker;
import cn.edu.archive.rag.embedding.EmbeddingClient;
import cn.edu.archive.rag.parse.DocumentParser;
import cn.edu.archive.rag.vector.VectorRecord;
import cn.edu.archive.rag.vector.VectorStore;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class IndexPipeline {
    private final IndexJobService jobs;
    private final ArchiveVersionDocumentSource documents;
    private final DocumentParser parser;
    private final DocumentChunker chunker;
    private final EmbeddingClient embeddings;
    private final VectorStore vectors;
    private final String modelId;
    private final int dimensions;
    private final int batchSize;

    public IndexPipeline(IndexJobService jobs, ArchiveVersionDocumentSource documents,
            DocumentParser parser, DocumentChunker chunker, EmbeddingClient embeddings,
            VectorStore vectors, @Value("${archive.rag.embedding-model:}") String modelId,
            @Value("${archive.rag.embedding-dimensions:0}") int dimensions,
            @Value("${archive.rag.embedding-batch-size:32}") int batchSize) {
        this.jobs = jobs;
        this.documents = documents;
        this.parser = parser;
        this.chunker = chunker;
        this.embeddings = embeddings;
        this.vectors = vectors;
        this.modelId = modelId;
        this.dimensions = dimensions;
        this.batchSize = batchSize;
    }

    public void process(IndexJobService.Job job) {
        if (job == null || job.id() < 1 || job.versionId() < 1) throw new IllegalArgumentException("Index job is invalid");
        if (modelId == null || modelId.isBlank() || dimensions < 1 || batchSize < 1 || batchSize > 100) {
            throw new IllegalStateException("Embedding model configuration is incomplete");
        }
        var chunks = chunker.chunk(parser.parse(documents.pathForVersion(job.versionId())));
        if (chunks.isEmpty()) throw new IllegalStateException("Document has no indexable chunks");
        List<String> texts = chunks.stream().map(cn.edu.archive.rag.chunk.TextChunk::text).toList();
        List<float[]> embedded = new java.util.ArrayList<>(chunks.size());
        for (int start = 0; start < texts.size(); start += batchSize) {
            List<float[]> batch = embeddings.embed(texts.subList(start, Math.min(texts.size(), start + batchSize)));
            int expected = Math.min(batchSize, texts.size() - start);
            if (batch == null || batch.size() != expected) throw new IllegalStateException("Embedding response count does not match chunks");
            embedded.addAll(batch);
        }
        long archiveId = documents.archiveIdForVersion(job.versionId());
        var records = new java.util.ArrayList<VectorRecord>(chunks.size());
        for (int index = 0; index < chunks.size(); index++) {
            float[] vector = embedded.get(index);
            if (vector == null || vector.length != dimensions) throw new IllegalStateException("Embedding dimension does not match configuration");
            var values = new java.util.ArrayList<Float>(vector.length);
            for (float value : vector) {
                if (!Float.isFinite(value)) throw new IllegalStateException("Embedding contains a non-finite value");
                values.add(value);
            }
            var chunk = chunks.get(index);
            String id = job.versionId() + "-" + chunk.chunkIndex() + "-" + chunk.contentHash();
            records.add(new VectorRecord(id, archiveId, job.versionId(), chunk.chunkIndex(), chunk.text(), chunk.pageNumber(),
                    chunk.paragraphStart(), chunk.paragraphEnd(), chunk.contentHash(), modelId, values));
        }
        vectors.upsert(List.copyOf(records));
        jobs.complete(job.id(), job.versionId(), chunks);
    }
}
