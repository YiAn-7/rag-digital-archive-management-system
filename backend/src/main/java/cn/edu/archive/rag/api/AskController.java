package cn.edu.archive.rag.api;

import cn.edu.archive.auth.model.CurrentUser;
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
    public AskController(AnswerService answers) { this.answers = answers; }

    @PostMapping("/ask")
    public AskResponse ask(@Valid @RequestBody AskRequest request, Authentication authentication, HttpServletRequest servletRequest) {
        CurrentUser user = (CurrentUser) authentication.getPrincipal();
        return answers.ask(user.id(), request, (String) servletRequest.getAttribute(TraceIdFilter.ATTRIBUTE));
    }
}
