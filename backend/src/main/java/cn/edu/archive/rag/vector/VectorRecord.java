package cn.edu.archive.rag.vector;

import java.util.List;

public record VectorRecord(String chunkId, long archiveId, long versionId, int chunkIndex, String content,
                           int pageNumber, int paragraphStart, int paragraphEnd,
                           String contentHash, String embeddingModelId, List<Float> vector) {
    public VectorRecord {
        if (chunkId == null || chunkId.isBlank() || archiveId < 1 || versionId < 1 || chunkIndex < 0
                || content == null || content.isBlank()
                || pageNumber < 1 || paragraphStart < 1 || paragraphEnd < paragraphStart
                || contentHash == null || contentHash.isBlank() || embeddingModelId == null || embeddingModelId.isBlank()
                || vector == null || vector.isEmpty()) {
            throw new IllegalArgumentException("Vector record fields are invalid");
        }
        vector = List.copyOf(vector);
    }
}
