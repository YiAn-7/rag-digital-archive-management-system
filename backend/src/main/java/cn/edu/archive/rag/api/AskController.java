package cn.edu.archive.rag.api;

import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.audit.AuditService;
import cn.edu.archive.common.trace.TraceIdFilter;
import cn.edu.archive.rag.answer.AnswerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rag")
public class AskController {
    private final AnswerService answers;
    private final AuditService audit;
    public AskController(AnswerService answers, AuditService audit) { this.answers = answers; this.audit = audit; }

    @PostMapping("/ask")
    public AskResponse ask(@Valid @RequestBody AskRequest request, Authentication authentication, HttpServletRequest servletRequest) {
        CurrentUser user = (CurrentUser) authentication.getPrincipal();
        String traceId = (String) servletRequest.getAttribute(TraceIdFilter.ATTRIBUTE);
        AskResponse response = answers.ask(user.id(), request, traceId);
        audit.recordWithCitations(user.id(), "RAG_ASK", "RAG_QA", null, "SUCCESS", traceId,
                response.citations().stream().map(citation -> citation.chunkId()).toList());
        return response;
    }
}
