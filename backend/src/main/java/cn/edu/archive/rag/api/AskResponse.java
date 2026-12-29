package cn.edu.archive.rag.api;

import cn.edu.archive.rag.answer.Citation;
import java.util.List;

public record AskResponse(String answer, boolean refused, List<Citation> citations, String traceId) {
    public AskResponse { citations = citations == null ? List.of() : List.copyOf(citations); }
}
