package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import cn.edu.archive.rag.embedding.OpenAiCompatibleEmbeddingClient;
import java.util.List;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OpenAiCompatibleEmbeddingClientTest {
    @Test
    void sendsCompatibleRequestAndOrdersEmbeddingsByInputIndex() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://embedding.example/v1/embeddings"))
                .andExpect(header("Authorization", "Bearer only-in-test"))
                .andExpect(jsonPath("$.model").value("text-embedding-v3"))
                .andExpect(jsonPath("$.dimensions").value(2))
                .andExpect(jsonPath("$.input[0]").value("first"))
                .andRespond(withSuccess("""
                        {"data":[{"index":1,"embedding":[0.3,0.4]},
                                  {"index":0,"embedding":[0.1,0.2]}]}
                        """, MediaType.APPLICATION_JSON));
        var client = new OpenAiCompatibleEmbeddingClient("https://embedding.example/v1/", "only-in-test",
                "text-embedding-v3", 2, builder.build());

        var result = client.embed(List.of("first", "second"));

        assertThat(result).hasSize(2);
        assertThat(result.get(0)).containsExactly(0.1f, 0.2f);
        assertThat(result.get(1)).containsExactly(0.3f, 0.4f);
        server.verify();
    }

    @Test
    void retriesTemporaryServerFailureButReturnsSanitizedProviderErrors() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://embedding.example/v1/embeddings"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo("https://embedding.example/v1/embeddings"))
                .andRespond(withSuccess("{\"data\":[{\"index\":0,\"embedding\":[0.1,0.2]}]}", MediaType.APPLICATION_JSON));
        var client = new OpenAiCompatibleEmbeddingClient("https://embedding.example/v1", "secret", "model", 2, builder.build());
        assertThat(client.embed(List.of("text"))).hasSize(1);
        server.verify();

        RestClient.Builder failingBuilder = RestClient.builder();
        MockRestServiceServer failingServer = MockRestServiceServer.bindTo(failingBuilder).build();
        failingServer.expect(requestTo("https://embedding.example/v1/embeddings"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("secret must not be echoed"));
        var failing = new OpenAiCompatibleEmbeddingClient("https://embedding.example/v1", "secret", "model", 2, failingBuilder.build());
        assertThatThrownBy(() -> failing.embed(List.of("text"))).isInstanceOf(IllegalStateException.class)
                .hasMessage("Embedding provider returned HTTP 401").hasMessageNotContaining("secret");
        failingServer.verify();
    }

    @Test
    void refusesIncompleteConfigurationAndMalformedProviderResponse() {
        var unconfigured = new OpenAiCompatibleEmbeddingClient("", "", "", 0, RestClient.builder().build());
        assertThatThrownBy(() -> unconfigured.embed(List.of("text"))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("configuration");
        assertThatThrownBy(() -> unconfigured.embed(List.of(" "))).isInstanceOf(IllegalArgumentException.class);

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://embedding.example/v1/embeddings"))
                .andRespond(withSuccess("{\"data\":[{\"index\":0,\"embedding\":[0.1]}]}", MediaType.APPLICATION_JSON));
        var malformed = new OpenAiCompatibleEmbeddingClient("https://embedding.example/v1", "test", "model", 2, builder.build());
        assertThatThrownBy(() -> malformed.embed(List.of("text"))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("shape");
        server.verify();
    }

    @Test
    void rejectsEachMissingProviderSettingAndInvalidInputShape() {
        var baseMissing = client("", "key", "model", 2);
        var keyMissing = client("https://embedding.example/v1", "", "model", 2);
        var modelMissing = client("https://embedding.example/v1", "key", "", 2);
        var dimensionsMissing = client("https://embedding.example/v1", "key", "model", 0);
        assertThatThrownBy(() -> baseMissing.embed(List.of("text"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> keyMissing.embed(List.of("text"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> modelMissing.embed(List.of("text"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> dimensionsMissing.embed(List.of("text"))).isInstanceOf(IllegalStateException.class);
        var configured = client("https://embedding.example/v1", "key", "model", 2);
        assertThatThrownBy(() -> configured.embed(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> configured.embed(List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> configured.embed(List.of("", "ok"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void retriesRateLimitAndNetworkErrorsAndSanitizesExhaustedRetries() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://embedding.example/v1/embeddings"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo("https://embedding.example/v1/embeddings"))
                .andRespond(request -> { throw new IOException("secret network detail"); });
        server.expect(requestTo("https://embedding.example/v1/embeddings"))
                .andRespond(withSuccess("{\"data\":[{\"index\":0,\"embedding\":[0.1,0.2]}]}", MediaType.APPLICATION_JSON));
        var client = new OpenAiCompatibleEmbeddingClient("https://embedding.example/v1", "secret", "model", 2, builder.build());
        assertThat(client.embed(List.of("text"))).hasSize(1);
        server.verify();

        RestClient.Builder failingBuilder = RestClient.builder();
        MockRestServiceServer failingServer = MockRestServiceServer.bindTo(failingBuilder).build();
        for (int attempt = 0; attempt < 3; attempt++) {
            failingServer.expect(requestTo("https://embedding.example/v1/embeddings"))
                    .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("secret backend detail"));
        }
        var failing = new OpenAiCompatibleEmbeddingClient("https://embedding.example/v1", "secret", "model", 2, failingBuilder.build());
        assertThatThrownBy(() -> failing.embed(List.of("text"))).isInstanceOf(IllegalStateException.class)
                .hasMessage("Embedding provider returned HTTP 503").hasMessageNotContaining("secret");
        failingServer.verify();
    }

    @Test
    void rejectsInvalidResponseCountAndNonFiniteValues() {
        assertResponseRejected("{\"data\":[]}", "count");
        assertResponseRejected("{\"data\":[{\"index\":0,\"embedding\":[null,0.2]}]}", "invalid vector");
        assertResponseRejected("{\"data\":[{\"index\":1,\"embedding\":[0.1,0.2]}]}", "shape");
        assertResponseRejected("{\"other\":[]}", "count");
    }

    private OpenAiCompatibleEmbeddingClient client(String baseUrl, String apiKey, String model, int dimensions) {
        return new OpenAiCompatibleEmbeddingClient(baseUrl, apiKey, model, dimensions, RestClient.builder().build());
    }

    private void assertResponseRejected(String body, String message) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://embedding.example/v1/embeddings"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        var client = new OpenAiCompatibleEmbeddingClient("https://embedding.example/v1", "test", "model", 2, builder.build());
        assertThatThrownBy(() -> client.embed(List.of("text"))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(message);
        server.verify();
    }
}
