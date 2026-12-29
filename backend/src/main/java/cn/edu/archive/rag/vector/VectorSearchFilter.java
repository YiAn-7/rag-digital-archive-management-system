package cn.edu.archive.rag.vector;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public record VectorSearchFilter(List<ArchiveVersionScope> scopes) {
    public VectorSearchFilter {
        if (scopes != null && scopes.stream().anyMatch(Objects::isNull)) throw new IllegalArgumentException("Vector scopes must not be null");
        scopes = scopes == null ? List.of() : scopes.stream().distinct().sorted().toList();
    }

    public VectorSearchFilter(List<Long> archiveIds, Long versionId) {
        this(toScopes(archiveIds, versionId));
        if (versionId != null && versionId < 1) throw new IllegalArgumentException("Vector filter ids must be positive");
    }

    public static VectorSearchFilter scoped(List<ArchiveVersionScope> scopes) {
        return new VectorSearchFilter(scopes);
    }

    public List<Long> archiveIds() {
        return scopes.stream().map(ArchiveVersionScope::archiveId).distinct().sorted().toList();
    }

    public String toMilvusExpression() {
        if (scopes.isEmpty()) return "archive_id == 0";
        if (scopes.stream().anyMatch(scope -> scope.versionId() == null)) {
            List<Long> archives = scopes.stream().filter(scope -> scope.versionId() == null)
                    .map(ArchiveVersionScope::archiveId).distinct().sorted().toList();
            String archiveExpression = "archive_id in [" + join(archives) + "]";
            List<ArchiveVersionScope> versioned = scopes.stream().filter(scope -> scope.versionId() != null).toList();
            if (versioned.isEmpty()) return archiveExpression;
            return "(" + archiveExpression + ") or (" + pairExpression(versioned) + ")";
        }
        List<Long> versions = scopes.stream().map(ArchiveVersionScope::versionId).distinct().toList();
        if (versions.size() == 1) return "archive_id in [" + join(archiveIds()) + "] and version_id == " + versions.get(0);
        return pairExpression(scopes);
    }

    private static List<ArchiveVersionScope> toScopes(List<Long> archiveIds, Long versionId) {
        if (archiveIds != null && archiveIds.stream().anyMatch(id -> id == null || id < 1)) {
            throw new IllegalArgumentException("Vector filter ids must be positive");
        }
        return archiveIds == null ? List.of() : archiveIds.stream().distinct().sorted()
                .map(id -> new ArchiveVersionScope(id, versionId)).toList();
    }

    private static String pairExpression(List<ArchiveVersionScope> values) {
        return values.stream().sorted().map(scope -> "(archive_id == " + scope.archiveId()
                + " and version_id == " + scope.versionId() + ")").collect(Collectors.joining(" or "));
    }

    private static String join(List<Long> values) {
        return values.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    public record ArchiveVersionScope(long archiveId, Long versionId) implements Comparable<ArchiveVersionScope> {
        public ArchiveVersionScope {
            if (archiveId < 1 || (versionId != null && versionId < 1)) {
                throw new IllegalArgumentException("Vector filter ids must be positive");
            }
        }
        @Override public int compareTo(ArchiveVersionScope other) {
            int archive = Long.compare(archiveId, other.archiveId);
            if (archive != 0) return archive;
            if (versionId == null) return other.versionId == null ? 0 : -1;
            if (other.versionId == null) return 1;
            return Long.compare(versionId, other.versionId);
        }
    }
}
