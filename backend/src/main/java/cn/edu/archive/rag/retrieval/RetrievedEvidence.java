package cn.edu.archive.rag.retrieval;

import cn.edu.archive.rag.vector.VectorSearchHit;

public record RetrievedEvidence(VectorSearchHit hit, String archiveName, String versionLabel) {
    public RetrievedEvidence {
        if (hit == null || archiveName == null || archiveName.isBlank() || versionLabel == null || versionLabel.isBlank()) {
            throw new IllegalArgumentException("Retrieved evidence is invalid");
        }
    }
}
