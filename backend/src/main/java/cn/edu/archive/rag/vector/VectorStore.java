package cn.edu.archive.rag.vector;

import java.util.List;

public interface VectorStore {
    void upsert(List<VectorRecord> records);
    List<VectorSearchHit> search(List<Float> queryVector, VectorSearchFilter filter, int topK);
    void deleteByVersion(long versionId);
}
