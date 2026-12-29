package cn.edu.archive.rag.answer;

import cn.edu.archive.rag.retrieval.RetrievedEvidence;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class CitationAssembler {
    public List<Citation> assemble(List<RetrievedEvidence> evidence) {
        if (evidence == null) return List.of();
        return evidence.stream().map(item -> {
            var hit = item.hit();
            return new Citation(hit.archiveId(), item.archiveName(), hit.versionId(), item.versionLabel(),
                    hit.content(), hit.pageNumber(), hit.paragraphStart(), hit.paragraphEnd(), hit.chunkId());
        }).toList();
    }
}
