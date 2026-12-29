package cn.edu.archive.rag.vector;

public record VectorSearchHit(String chunkId, long archiveId, long versionId, int chunkIndex,
                              String content, int pageNumber, int paragraphStart, int paragraphEnd,
                              String contentHash, String embeddingModelId, float score) {
    public VectorSearchHit {
        if (chunkId == null || chunkId.isBlank() || archiveId < 1 || versionId < 1 || chunkIndex < 0
                || content == null || pageNumber < 1 || paragraphStart < 1 || paragraphEnd < paragraphStart
                || contentHash == null || contentHash.isBlank() || embeddingModelId == null || embeddingModelId.isBlank()
                || !Float.isFinite(score)) {
            throw new IllegalArgumentException("Vector search hit is invalid");
        }
    }
}
