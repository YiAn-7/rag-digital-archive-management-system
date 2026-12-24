package cn.edu.archive.common;

import cn.edu.archive.ArchiveApplication;
import java.sql.DriverManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.flywaydb.core.Flyway;
import static org.assertj.core.api.Assertions.assertThat;

class LocalConfigurationTest {
    @Test
    void localProfileBootstrapsRealDataSourceAndFlywayWithAiDisabled() throws Exception {
        String base = System.getenv("MYSQL_TEST_URL");
        assertThat(base).as("MYSQL_TEST_URL must identify an isolated MySQL test instance").isNotBlank();
        String user = System.getenv().getOrDefault("MYSQL_TEST_USER", "root");
        String password = System.getenv().getOrDefault("MYSQL_TEST_PASSWORD", "");
        String schema = "archive_test_" + UUID.randomUUID().toString().replace("-", "");
        try (var admin = DriverManager.getConnection(base, user, password)) {
            admin.createStatement().execute("CREATE DATABASE " + schema);
            try (var context = new SpringApplicationBuilder(ArchiveApplication.class).run(
                    "--spring.profiles.active=local", "--server.port=0",
                    "--spring.datasource.url=" + base + schema + "?serverTimezone=Asia/Shanghai",
                    "--spring.datasource.username=" + user, "--spring.datasource.password=" + password,
                    "--archive.jwt.signing-key=test-only-signing-key-at-least-32-bytes-long")) {
                assertThat(context.getBean(Flyway.class).info().current().getVersion().toString()).isEqualTo("3");
                try (var connection = context.getBean(javax.sql.DataSource.class).getConnection();
                     var rows = connection.createStatement().executeQuery("SELECT count(*) FROM sys_user")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getInt(1)).isEqualTo(5);
                }
                assertThat(context.getBeansOfType(ChatModel.class)).isEmpty();
                assertThat(context.getBeansOfType(EmbeddingModel.class)).isEmpty();
                assertThat(context.containsBean("openAiImageModel")).isFalse();
                assertThat(context.containsBean("openAiAudioSpeechModel")).isFalse();
                assertThat(context.containsBean("openAiAudioTranscriptionModel")).isFalse();
                assertThat(context.containsBean("openAiModerationModel")).isFalse();
            } finally {
                admin.createStatement().execute("DROP DATABASE " + schema);
            }
        }
    }
}
