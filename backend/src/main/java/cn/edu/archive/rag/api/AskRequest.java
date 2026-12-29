package cn.edu.archive.rag.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AskRequest(@NotBlank @Size(max = 2000) String question,
                         @Size(max = 50) List<Long> archiveIds,
                         Long versionId) {
    public AskRequest {
        if (archiveIds != null && archiveIds.stream().anyMatch(id -> id == null || id < 1)
                || (versionId != null && versionId < 1)) throw new IllegalArgumentException("RAG filters are invalid");
        archiveIds = archiveIds == null ? null : archiveIds.stream().distinct().sorted().toList();
    }
}
