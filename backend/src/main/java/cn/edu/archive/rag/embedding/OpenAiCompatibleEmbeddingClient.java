package cn.edu.archive.rag.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Component
public class OpenAiCompatibleEmbeddingClient implements EmbeddingClient {
    private final RestClient client;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int dimensions;

    @Autowired
    public OpenAiCompatibleEmbeddingClient(
            @Value("${spring.ai.openai.embedding.base-url:}") String baseUrl,
            @Value("${spring.ai.openai.embedding.api-key:}") String apiKey,
            @Value("${spring.ai.openai.embedding.options.model:}") String model,
            @Value("${archive.rag.embedding-dimensions:0}") int dimensions,
            @Value("${archive.rag.embedding-connect-timeout:3s}") Duration connectTimeout,
            @Value("${archive.rag.embedding-read-timeout:20s}") Duration readTimeout) {
        this(baseUrl, apiKey, model, dimensions, connectTimeout, readTimeout, RestClient.builder());
    }

    OpenAiCompatibleEmbeddingClient(String baseUrl, String apiKey, String model, int dimensions,
            Duration connectTimeout, Duration readTimeout, RestClient.Builder builder) {
        this(baseUrl, apiKey, model, dimensions, createClient(connectTimeout, readTimeout, builder));
    }

    public OpenAiCompatibleEmbeddingClient(String baseUrl, String apiKey, String model, int dimensions, RestClient client) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.replaceAll("/+$", "");
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model == null ? "" : model;
        this.dimensions = dimensions;
        this.client = client;
    }

    private static RestClient createClient(Duration connectTimeout, Duration readTimeout, RestClient.Builder builder) {
        var http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        var requestFactory = new JdkClientHttpRequestFactory(http);
        requestFactory.setReadTimeout(readTimeout);
        return builder.requestFactory(requestFactory).build();
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (texts == null || texts.isEmpty() || texts.stream().anyMatch(text -> text == null || text.isBlank())) {
            throw new IllegalArgumentException("Embedding input must contain non-empty text");
        }
        if (baseUrl.isBlank() || apiKey.isBlank() || model.isBlank() || dimensions < 1) {
            throw new IllegalStateException("Embedding provider configuration is incomplete");
        }
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                JsonNode response = client.post().uri(baseUrl + "/embeddings")
                        .header("Authorization", "Bearer " + apiKey)
                        .body(new EmbeddingRequest(model, texts, dimensions))
                        .retrieve().body(JsonNode.class);
                return readVectors(response, texts.size());
            } catch (RestClientResponseException exception) {
                if (attempt == 2 || !retryable(exception.getStatusCode())) {
                    throw new IllegalStateException("Embedding provider returned HTTP " + exception.getStatusCode().value());
                }
                pauseBeforeRetry(attempt);
            } catch (ResourceAccessException exception) {
                if (attempt == 2) throw new IllegalStateException("Embedding provider request failed");
                pauseBeforeRetry(attempt);
            }
        }
        throw new IllegalStateException("Embedding provider request failed");
    }

    private List<float[]> readVectors(JsonNode response, int expectedCount) {
        JsonNode data = response == null ? null : response.get("data");
        if (data == null || !data.isArray() || data.size() != expectedCount) {
            throw new IllegalStateException("Embedding provider response count is invalid");
        }
        List<JsonNode> entries = new ArrayList<>();
        data.forEach(entries::add);
        entries.sort(Comparator.comparingInt(entry -> entry.path("index").asInt(-1)));
        var vectors = new ArrayList<float[]>(expectedCount);
        for (int index = 0; index < entries.size(); index++) {
            JsonNode values = entries.get(index).get("embedding");
            if (entries.get(index).path("index").asInt(-1) != index || values == null || !values.isArray()
                    || values.size() != dimensions) {
                throw new IllegalStateException("Embedding provider response shape is invalid");
            }
            float[] vector = new float[dimensions];
            for (int valueIndex = 0; valueIndex < dimensions; valueIndex++) {
                double value = values.get(valueIndex).asDouble(Double.NaN);
                if (!Double.isFinite(value)) throw new IllegalStateException("Embedding provider returned an invalid vector");
                vector[valueIndex] = (float) value;
            }
            vectors.add(vector);
        }
        return List.copyOf(vectors);
    }

    private boolean retryable(HttpStatusCode status) {
        return status.value() == 429 || status.is5xxServerError();
    }

    private void pauseBeforeRetry(int attempt) {
        try {
            Thread.sleep(100L * (attempt + 1));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Embedding provider retry was interrupted");
        }
    }

    private record EmbeddingRequest(String model, List<String> input, int dimensions) { }
}
