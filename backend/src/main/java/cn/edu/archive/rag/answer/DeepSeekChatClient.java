package cn.edu.archive.rag.answer;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class DeepSeekChatClient implements ChatCompletionClient {
    private final RestClient client;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final Semaphore requests;
    private final long permitWaitMillis;

    @Autowired
    public DeepSeekChatClient(@Value("${spring.ai.openai.chat.base-url:}") String baseUrl,
            @Value("${spring.ai.openai.chat.api-key:}") String apiKey,
            @Value("${spring.ai.openai.chat.options.model:}") String model,
            @Value("${archive.rag.answer-connect-timeout:3s}") Duration connectTimeout,
            @Value("${archive.rag.answer-read-timeout:60s}") Duration readTimeout,
            @Value("${archive.rag.answer-max-concurrent:4}") int maxConcurrent,
            @Value("${archive.rag.answer-permit-wait-ms:100}") long permitWaitMillis) {
        this(baseUrl, apiKey, model, createClient(connectTimeout, readTimeout), maxConcurrent, permitWaitMillis);
    }

    public DeepSeekChatClient(String baseUrl, String apiKey, String model, RestClient client,
            int maxConcurrent, long permitWaitMillis) {
        if (maxConcurrent < 1 || maxConcurrent > 64 || permitWaitMillis < 0) {
            throw new IllegalArgumentException("Answer concurrency limits are invalid");
        }
        this.baseUrl = baseUrl == null ? "" : baseUrl.replaceAll("/+$", "");
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model == null ? "" : model;
        this.client = client;
        this.requests = new Semaphore(maxConcurrent, true);
        this.permitWaitMillis = permitWaitMillis;
    }

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        if (systemPrompt == null || systemPrompt.isBlank() || userPrompt == null || userPrompt.isBlank()) {
            throw new IllegalArgumentException("Chat prompts must not be empty");
        }
        if (baseUrl.isBlank() || apiKey.isBlank() || model.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Answer model is not configured");
        }
        try {
            if (!requests.tryAcquire(permitWaitMillis, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Answer service is busy");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Answer request was interrupted");
        }
        try {
            for (int attempt = 0; attempt < 3; attempt++) {
                try {
                    JsonNode response = client.post().uri(baseUrl + "/chat/completions")
                            .header("Authorization", "Bearer " + apiKey)
                            .body(new ChatRequest(model, List.of(new Message("system", systemPrompt),
                                    new Message("user", userPrompt))))
                            .retrieve().body(JsonNode.class);
                    JsonNode content = response == null ? null : response.path("choices").path(0).path("message").path("content");
                    if (content == null || !content.isTextual() || content.asText().isBlank()) {
                        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Answer model returned no answer");
                    }
                    return content.asText();
                } catch (RestClientResponseException exception) {
                    if (attempt == 2 || !retryable(exception.getStatusCode())) {
                        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                                "Answer model returned HTTP " + exception.getStatusCode().value());
                    }
                    pause(attempt);
                } catch (ResourceAccessException exception) {
                    if (attempt == 2) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Answer model request failed");
                    pause(attempt);
                }
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Answer model request failed");
        } finally {
            requests.release();
        }
    }

    @Override public String modelId() { return model; }

    private boolean retryable(HttpStatusCode status) { return status.value() == 429 || status.is5xxServerError(); }
    private void pause(int attempt) {
        try { Thread.sleep(100L * (attempt + 1)); }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Answer retry was interrupted");
        }
    }
    private static RestClient createClient(Duration connectTimeout, Duration readTimeout) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(connectTimeout).build());
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(factory).build();
    }

    private record ChatRequest(String model, List<Message> messages) { }
    private record Message(String role, String content) { }
}
