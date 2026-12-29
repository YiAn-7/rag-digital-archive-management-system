package cn.edu.archive.rag.vector;

import java.util.List;

public record VectorSearchFilter(List<Long> archiveIds, Long versionId) {
    public VectorSearchFilter {
        if (archiveIds != null && archiveIds.stream().anyMatch(id -> id == null || id < 1)
                || (versionId != null && versionId < 1)) {
            throw new IllegalArgumentException("Vector filter ids must be positive");
        }
        archiveIds = archiveIds == null ? List.of() : archiveIds.stream().distinct().sorted().toList();
    }

    public String toMilvusExpression() {
        if (archiveIds.isEmpty()) return "archive_id == 0";
        String archives = archiveIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        String filter = "archive_id in [" + archives + "]";
        return versionId == null ? filter : filter + " and version_id == " + versionId;
    }
}
