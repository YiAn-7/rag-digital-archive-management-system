package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import cn.edu.archive.rag.answer.DeepSeekChatClient;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class DeepSeekChatClientTest {
    @Test
    void sendsSystemAndEvidencePromptsAndParsesAnswer() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://chat.example/v1/chat/completions"))
                .andExpect(header("Authorization", "Bearer only-in-test"))
                .andExpect(jsonPath("$.model").value("deepseek-chat"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].content").value("evidence text"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"supported answer [1]\"}}]}", MediaType.APPLICATION_JSON));
        var client = new DeepSeekChatClient("https://chat.example/v1", "only-in-test", "deepseek-chat", builder.build(), 2, 0);

        assertThat(client.complete("fixed rules", "evidence text")).isEqualTo("supported answer [1]");
        assertThat(client.modelId()).isEqualTo("deepseek-chat");
        server.verify();
    }

    @Test
    void retriesTemporaryFailuresAndDoesNotExposeProviderBodies() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://chat.example/v1/chat/completions")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo("https://chat.example/v1/chat/completions")).andRespond(request -> { throw new IOException("secret transport detail"); });
        server.expect(requestTo("https://chat.example/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\"answer\"}}]}", MediaType.APPLICATION_JSON));
        var client = new DeepSeekChatClient("https://chat.example/v1", "secret", "model", builder.build(), 1, 0);
        assertThat(client.complete("system", "question")).isEqualTo("answer");
        server.verify();

        RestClient.Builder failingBuilder = RestClient.builder();
        MockRestServiceServer failingServer = MockRestServiceServer.bindTo(failingBuilder).build();
        failingServer.expect(requestTo("https://chat.example/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("secret provider details"));
        var failing = new DeepSeekChatClient("https://chat.example/v1", "secret", "model", failingBuilder.build(), 1, 0);
        assertThatThrownBy(() -> failing.complete("system", "question")).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("401").hasMessageNotContaining("secret");
        failingServer.verify();
    }

    @Test
    void validatesPromptsConfigurationConcurrencyAndEmptyResponses() throws Exception {
        var unconfigured = new DeepSeekChatClient("", "", "", RestClient.builder().build(), 1, 0);
        assertThatThrownBy(() -> unconfigured.complete("system", "question"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("not configured");
        assertThatThrownBy(() -> unconfigured.complete(" ", "question")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DeepSeekChatClient("", "", "", RestClient.builder().build(), 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DeepSeekChatClient("", "", "", RestClient.builder().build(), 65, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DeepSeekChatClient("", "", "", RestClient.builder().build(), 1, -1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new DeepSeekChatClient(null, null, null, RestClient.builder().build(), 1, 0).modelId()).isEmpty();

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://chat.example/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON));
        var empty = new DeepSeekChatClient("https://chat.example/v1", "key", "model", builder.build(), 1, 0);
        assertThatThrownBy(() -> empty.complete("system", "question")).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("no answer");
        server.verify();

        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        RestClient.Builder blockingBuilder = RestClient.builder();
        MockRestServiceServer blockingServer = MockRestServiceServer.bindTo(blockingBuilder).build();
        blockingServer.expect(requestTo("https://chat.example/v1/chat/completions")).andRespond(request -> {
            entered.countDown();
            try { release.await(2, TimeUnit.SECONDS); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); throw new IOException("test interrupted", exception); }
            return withSuccess("{\"choices\":[{\"message\":{\"content\":\"answer\"}}]}", MediaType.APPLICATION_JSON)
                    .createResponse(request);
        });
        var limited = new DeepSeekChatClient("https://chat.example/v1", "key", "model", blockingBuilder.build(), 1, 0);
        FutureTask<String> first = new FutureTask<>(() -> limited.complete("system", "question"));
        Thread thread = new Thread(first);
        thread.start();
        assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
        assertThatThrownBy(() -> limited.complete("system", "question")).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("busy");
        release.countDown();
        assertThat(first.get(2, TimeUnit.SECONDS)).isEqualTo("answer");
        blockingServer.verify();
    }

    @Test
    void rejectsEachMissingSettingAndRetriesExhaustedServerAndTransportFailures() {
        var missingBase = new DeepSeekChatClient("", "key", "model", RestClient.builder().build(), 1, 0);
        var missingKey = new DeepSeekChatClient("https://chat.example/v1", "", "model", RestClient.builder().build(), 1, 0);
        var missingModel = new DeepSeekChatClient("https://chat.example/v1", "key", "", RestClient.builder().build(), 1, 0);
        assertThatThrownBy(() -> missingBase.complete("system", "question")).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> missingKey.complete("system", "question")).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> missingModel.complete("system", "question")).isInstanceOf(ResponseStatusException.class);
        var configured = new DeepSeekChatClient("https://chat.example/v1", "key", "model", RestClient.builder().build(), 1, 0);
        assertThatThrownBy(() -> configured.complete(null, "question")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> configured.complete("system", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> configured.complete("system", " ")).isInstanceOf(IllegalArgumentException.class);

        RestClient.Builder serverBuilder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(serverBuilder).build();
        for (int attempt = 0; attempt < 3; attempt++) {
            server.expect(requestTo("https://chat.example/v1/chat/completions")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        }
        var unavailable = new DeepSeekChatClient("https://chat.example/v1", "key", "model", serverBuilder.build(), 1, 0);
        assertThatThrownBy(() -> unavailable.complete("system", "question"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
        server.verify();

        RestClient.Builder networkBuilder = RestClient.builder();
        MockRestServiceServer network = MockRestServiceServer.bindTo(networkBuilder).build();
        for (int attempt = 0; attempt < 3; attempt++) {
            network.expect(requestTo("https://chat.example/v1/chat/completions"))
                    .andRespond(request -> { throw new IOException("private transport details"); });
        }
        var offline = new DeepSeekChatClient("https://chat.example/v1", "key", "model", networkBuilder.build(), 1, 0);
        assertThatThrownBy(() -> offline.complete("system", "question"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("request failed");
        network.verify();

        RestClient.Builder blankBuilder = RestClient.builder();
        MockRestServiceServer blankServer = MockRestServiceServer.bindTo(blankBuilder).build();
        blankServer.expect(requestTo("https://chat.example/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":\" \"}}]}", MediaType.APPLICATION_JSON));
        var blank = new DeepSeekChatClient("https://chat.example/v1", "key", "model", blankBuilder.build(), 1, 0);
        assertThatThrownBy(() -> blank.complete("system", "question"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("no answer");
        blankServer.verify();

        RestClient.Builder nullBuilder = RestClient.builder();
        MockRestServiceServer nullServer = MockRestServiceServer.bindTo(nullBuilder).build();
        nullServer.expect(requestTo("https://chat.example/v1/chat/completions"))
                .andRespond(withSuccess("null", MediaType.APPLICATION_JSON));
        var nullBody = new DeepSeekChatClient("https://chat.example/v1", "key", "model", nullBuilder.build(), 1, 0);
        assertThatThrownBy(() -> nullBody.complete("system", "question"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("no answer");
        nullServer.verify();

        RestClient.Builder nonTextBuilder = RestClient.builder();
        MockRestServiceServer nonTextServer = MockRestServiceServer.bindTo(nonTextBuilder).build();
        nonTextServer.expect(requestTo("https://chat.example/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[{\"message\":{\"content\":12}}]}", MediaType.APPLICATION_JSON));
        var nonText = new DeepSeekChatClient("https://chat.example/v1", "key", "model", nonTextBuilder.build(), 1, 0);
        assertThatThrownBy(() -> nonText.complete("system", "question"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("no answer");
        nonTextServer.verify();

        RestClient.Builder interruptedBuilder = RestClient.builder();
        MockRestServiceServer interruptedServer = MockRestServiceServer.bindTo(interruptedBuilder).build();
        interruptedServer.expect(requestTo("https://chat.example/v1/chat/completions")).andRespond(request -> {
            Thread.currentThread().interrupt();
            return withStatus(HttpStatus.SERVICE_UNAVAILABLE).createResponse(request);
        });
        var interrupted = new DeepSeekChatClient("https://chat.example/v1", "key", "model", interruptedBuilder.build(), 1, 0);
        assertThatThrownBy(() -> interrupted.complete("system", "question"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("retry was interrupted");
        Thread.interrupted();
        interruptedServer.verify();
    }

    @Test
    void returnsUnavailableWhenTheCallerIsInterruptedWaitingForConcurrencyPermit() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://chat.example/v1/chat/completions")).andRespond(request -> {
            entered.countDown();
            try { release.await(2, TimeUnit.SECONDS); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); throw new IOException("interrupted", exception); }
            return withSuccess("{\"choices\":[{\"message\":{\"content\":\"answer\"}}]}", MediaType.APPLICATION_JSON)
                    .createResponse(request);
        });
        var client = new DeepSeekChatClient("https://chat.example/v1", "key", "model", builder.build(), 1, 5_000);
        FutureTask<String> first = new FutureTask<>(() -> client.complete("system", "question"));
        Thread firstThread = new Thread(first);
        firstThread.start();
        assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();

        FutureTask<String> waiting = new FutureTask<>(() -> {
            secondStarted.countDown();
            return client.complete("system", "question");
        });
        Thread waitingThread = new Thread(waiting);
        waitingThread.start();
        assertThat(secondStarted.await(2, TimeUnit.SECONDS)).isTrue();
        waitingThread.interrupt();
        assertThatThrownBy(() -> waiting.get(2, TimeUnit.SECONDS))
                .isInstanceOf(java.util.concurrent.ExecutionException.class)
                .hasCauseInstanceOf(ResponseStatusException.class);
        release.countDown();
        assertThat(first.get(2, TimeUnit.SECONDS)).isEqualTo("answer");
        server.verify();
    }
}
