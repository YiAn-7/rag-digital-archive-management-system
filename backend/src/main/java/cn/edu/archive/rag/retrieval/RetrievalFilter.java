package cn.edu.archive.rag.retrieval;

import java.util.List;

public record RetrievalFilter(List<Long> archiveIds, Long versionId) {
    public RetrievalFilter {
        if (archiveIds != null && (archiveIds.stream().anyMatch(id -> id == null || id < 1)
                || archiveIds.stream().distinct().count() > 50) || (versionId != null && versionId < 1)) {
            throw new IllegalArgumentException("Retrieval filter is invalid");
        }
        archiveIds = archiveIds == null ? null : archiveIds.stream().distinct().sorted().toList();
    }
}
