package cn.edu.archive.rag.answer;

import cn.edu.archive.rag.api.AskRequest;
import cn.edu.archive.rag.api.AskResponse;
import cn.edu.archive.rag.retrieval.AuthorizedRetrievalService;
import cn.edu.archive.rag.retrieval.RetrievalFilter;
import cn.edu.archive.rag.retrieval.RetrievedEvidence;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AnswerService {
    private static final String INSUFFICIENT_ANSWER = "在当前有权访问的档案中没有足够依据回答这个问题。";
    private final AuthorizedRetrievalService retrieval;
    private final PromptTemplate prompts;
    private final ChatCompletionClient chat;
    private final CitationAssembler citations;
    private final AnswerHistoryRepository history;
    private final float minimumSimilarity;

    public AnswerService(AuthorizedRetrievalService retrieval, PromptTemplate prompts, ChatCompletionClient chat,
            CitationAssembler citations, AnswerHistoryRepository history,
            @Value("${archive.rag.minimum-similarity:0.35}") float minimumSimilarity) {
        if (minimumSimilarity < -1 || minimumSimilarity > 1) throw new IllegalArgumentException("Similarity threshold is invalid");
        this.retrieval = retrieval;
        this.prompts = prompts;
        this.chat = chat;
        this.citations = citations;
        this.history = history;
        this.minimumSimilarity = minimumSimilarity;
    }

    public AskResponse ask(long userId, AskRequest request, String traceId) {
        if (request == null || userId < 1) throw new IllegalArgumentException("Question request is invalid");
        long started = System.nanoTime();
        List<RetrievedEvidence> evidence = retrieval.retrieve(userId, request.question(),
                new RetrievalFilter(request.archiveIds(), request.versionId()));
        boolean refused = evidence.isEmpty() || evidence.stream().mapToDouble(item -> item.hit().score()).max().orElse(-1) < minimumSimilarity;
        String answer;
        List<Citation> citationsForAnswer;
        if (refused) {
            answer = INSUFFICIENT_ANSWER;
            citationsForAnswer = List.of();
        } else {
            answer = chat.complete(PromptTemplate.SYSTEM_PROMPT, prompts.userPrompt(request.question(), evidence));
            citationsForAnswer = citations.assemble(evidence);
        }
        long durationMillis = Math.max(0, (System.nanoTime() - started) / 1_000_000);
        history.save(userId, request.question(), answer, chat.modelId(), durationMillis, refused, citationsForAnswer);
        return new AskResponse(answer, refused, citationsForAnswer, traceId);
    }
}
