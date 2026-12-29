package cn.edu.archive.rag.retrieval;

import cn.edu.archive.loan.service.ArchiveAccessService;
import cn.edu.archive.rag.embedding.EmbeddingClient;
import cn.edu.archive.rag.vector.VectorSearchFilter;
import cn.edu.archive.rag.vector.VectorSearchHit;
import cn.edu.archive.rag.vector.VectorStore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthorizedRetrievalService {
    private final ArchiveAccessService access;
    private final EmbeddingClient embeddings;
    private final VectorStore vectors;
    private final int topK;

    public AuthorizedRetrievalService(ArchiveAccessService access, EmbeddingClient embeddings, VectorStore vectors,
            @Value("${archive.rag.retrieval-top-k:5}") int topK) {
        if (topK < 1 || topK > 20) throw new IllegalArgumentException("Retrieval topK must be between 1 and 20");
        this.access = access;
        this.embeddings = embeddings;
        this.vectors = vectors;
        this.topK = topK;
    }

    public List<RetrievedEvidence> retrieve(long userId, String question, RetrievalFilter requested) {
        if (userId < 1 || question == null || question.isBlank() || requested == null) {
            throw new IllegalArgumentException("Retrieval request is invalid");
        }
        Instant now = Instant.now();
        List<ArchiveAccessService.AuthorizedVersion> authorized = access.authorizedVersions(userId, requested.versionId(), now);
        if (authorized.isEmpty() || (requested.archiveIds() != null && requested.archiveIds().isEmpty())) return List.of();
        var requestedIds = requested.archiveIds() == null ? null : requested.archiveIds().stream().collect(java.util.stream.Collectors.toSet());
        List<ArchiveAccessService.AuthorizedVersion> scoped = authorized.stream()
                .filter(version -> requestedIds == null || requestedIds.contains(version.archiveId())).toList();
        if (scoped.isEmpty()) return List.of();

        List<float[]> queryEmbeddings;
        try { queryEmbeddings = embeddings.embed(List.of(question)); }
        catch (RuntimeException exception) { throw unavailable("Embedding service is unavailable"); }
        if (queryEmbeddings == null || queryEmbeddings.size() != 1 || queryEmbeddings.get(0) == null
                || queryEmbeddings.get(0).length == 0) throw unavailable("Embedding service returned an invalid vector");
        var queryVector = new ArrayList<Float>(queryEmbeddings.get(0).length);
        for (float value : queryEmbeddings.get(0)) {
            if (!Float.isFinite(value)) throw unavailable("Embedding service returned an invalid vector");
            queryVector.add(value);
        }
        var scopes = scoped.stream().map(version -> new VectorSearchFilter.ArchiveVersionScope(version.archiveId(), version.versionId())).toList();
        List<VectorSearchHit> hits;
        try { hits = vectors.search(queryVector, VectorSearchFilter.scoped(scopes), topK); }
        catch (RuntimeException exception) { throw unavailable("Vector search service is unavailable"); }
        Map<String, ArchiveAccessService.AuthorizedVersion> allowed = new HashMap<>();
        for (var version : scoped) allowed.put(key(version.archiveId(), version.versionId()), version);
        List<RetrievedEvidence> evidence = new ArrayList<>();
        if (hits == null) throw unavailable("Vector search service returned an invalid response");
        for (VectorSearchHit hit : hits) {
            if (hit == null) continue;
            var version = allowed.get(key(hit.archiveId(), hit.versionId()));
            if (version == null || !access.canRead(userId, hit.archiveId(), hit.versionId(), Instant.now()).allowed()) continue;
            evidence.add(new RetrievedEvidence(hit, version.archiveName(), version.versionLabel()));
            if (evidence.size() >= topK) break;
        }
        return List.copyOf(evidence);
    }

    private String key(long archiveId, long versionId) { return archiveId + ":" + versionId; }
    private ResponseStatusException unavailable(String reason) { return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, reason); }
}
