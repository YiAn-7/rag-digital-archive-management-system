package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.edu.archive.rag.answer.AnswerHistoryRepository;
import cn.edu.archive.rag.answer.AnswerService;
import cn.edu.archive.rag.answer.ChatCompletionClient;
import cn.edu.archive.rag.answer.CitationAssembler;
import cn.edu.archive.rag.answer.PromptTemplate;
import cn.edu.archive.rag.api.AskRequest;
import cn.edu.archive.rag.retrieval.AuthorizedRetrievalService;
import cn.edu.archive.rag.retrieval.RetrievalFilter;
import cn.edu.archive.rag.retrieval.RetrievedEvidence;
import cn.edu.archive.rag.vector.VectorSearchHit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AnswerServiceTest {
    private final AuthorizedRetrievalService retrieval = mock(AuthorizedRetrievalService.class);
    private final ChatCompletionClient chat = mock(ChatCompletionClient.class);
    private final AnswerHistoryRepository history = mock(AnswerHistoryRepository.class);
    private final PromptTemplate prompts = new PromptTemplate();
    private final CitationAssembler citations = new CitationAssembler();
    private final AnswerService answers = new AnswerService(retrieval, prompts, chat, citations, history, 0.35f);

    @Test
    void answersOnlyFromEvidenceAndAssemblesCitationFromRetrievedMetadata() {
        var evidence = List.of(evidence("chunk-1", 0.77f));
        when(retrieval.retrieve(eq(101L), eq("retention?"), any(RetrievalFilter.class))).thenReturn(evidence);
        when(chat.complete(any(), any())).thenReturn("七年 [1]");
        when(chat.modelId()).thenReturn("deepseek-chat");

        var response = answers.ask(101, new AskRequest("retention?", null, null), "trace-1");

        assertThat(response.answer()).isEqualTo("七年 [1]");
        assertThat(response.refused()).isFalse();
        assertThat(response.traceId()).isEqualTo("trace-1");
        assertThat(response.citations()).singleElement().satisfies(citation -> {
            assertThat(citation.archiveName()).isEqualTo("Retention schedule");
            assertThat(citation.versionLabel()).isEqualTo("v2");
            assertThat(citation.pageNumber()).isEqualTo(4);
            assertThat(citation.quote()).isEqualTo("Keep finance records for seven years.");
        });
        var userPrompt = ArgumentCaptor.forClass(String.class);
        verify(chat).complete(eq(PromptTemplate.SYSTEM_PROMPT), userPrompt.capture());
        assertThat(userPrompt.getValue()).contains("Keep finance records for seven years.", "证据 1");
        verify(history).save(eq(101L), eq("retention?"), eq("七年 [1]"), eq("deepseek-chat"), anyLong(), eq(false), any());
    }

    @Test
    void refusesWithoutEvidenceAndBelowSimilarityThresholdWithoutCallingModel() {
        when(retrieval.retrieve(eq(101L), eq("unsupported?"), any(RetrievalFilter.class))).thenReturn(List.of());
        var noEvidence = answers.ask(101, new AskRequest("unsupported?", null, null), "trace-empty");
        assertThat(noEvidence.refused()).isTrue();
        assertThat(noEvidence.answer()).contains("没有足够依据");
        assertThat(noEvidence.citations()).isEmpty();

        when(retrieval.retrieve(eq(101L), eq("weak?"), any(RetrievalFilter.class))).thenReturn(List.of(evidence("weak", 0.1f)));
        var weak = answers.ask(101, new AskRequest("weak?", null, null), "trace-weak");
        assertThat(weak.refused()).isTrue();
        verify(chat, never()).complete(any(), any());
        verify(history).save(eq(101L), eq("weak?"), any(), any(), anyLong(), eq(true), eq(List.of()));
    }

    @Test
    void validatesUserRequestAndSimilarityConfiguration() {
        assertThatThrownBy(() -> answers.ask(0, new AskRequest("question", null, null), "trace"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> answers.ask(101, null, "trace")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AnswerService(retrieval, prompts, chat, citations, history, 1.1f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AnswerService(retrieval, prompts, chat, citations, history, -1.1f))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private RetrievedEvidence evidence(String id, float score) {
        return new RetrievedEvidence(new VectorSearchHit(id, 8, 16, 0, "Keep finance records for seven years.",
                4, 7, 7, "hash", "text-embedding-v3", score), "Retention schedule", "v2");
    }
}
