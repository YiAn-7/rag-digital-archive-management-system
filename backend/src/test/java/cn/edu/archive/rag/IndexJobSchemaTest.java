package cn.edu.archive.rag;

import cn.edu.archive.rag.index.IndexJobService;
import cn.edu.archive.rag.answer.AnswerHistoryRepository;
import cn.edu.archive.rag.answer.Citation;
import cn.edu.archive.rag.chunk.DocumentChunker;
import java.sql.DriverManager;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.flywaydb.core.Flyway;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IndexJobSchemaTest {
    @Test
    void permitsOneActiveJobPerVersionAndRetriesFailedJobs() throws Exception {
        String base = System.getenv("MYSQL_TEST_URL");
        assertThat(base).as("MYSQL_TEST_URL must point to the isolated MySQL test instance").isNotBlank();
        String user = System.getenv().getOrDefault("MYSQL_TEST_USER", "root");
        String password = System.getenv().getOrDefault("MYSQL_TEST_PASSWORD", "");
        String schema = "archive_test_" + UUID.randomUUID().toString().replace("-", "");
        try (var admin = DriverManager.getConnection(base, user, password)) {
            admin.createStatement().execute("CREATE DATABASE " + schema);
            try {
                String url = base + schema + "?serverTimezone=Asia/Shanghai";
                assertThat(Flyway.configure().dataSource(url, user, password).load().migrate().migrationsExecuted).isEqualTo(7);
                var dataSource = new DriverManagerDataSource(url, user, password);
                var jdbc = new JdbcTemplate(dataSource);
                jdbc.update("INSERT INTO sys_department(id,name) VALUES(901,'Task six test')");
                jdbc.update("INSERT INTO sys_user(id,username,password_hash,department_id) VALUES(901,'task6','$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',901)");
                jdbc.update("INSERT INTO archive(id,title,created_by) VALUES(901,'Task six test',901)");
                jdbc.update("INSERT INTO archive_file(id,storage_key,sha256,size_bytes,media_type) VALUES(901,?,'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',1,'text/plain')", UUID.randomUUID().toString());
                jdbc.update("INSERT INTO archive_version(id,archive_id,version_number,original_filename,file_id,uploaded_by) VALUES(901,901,1,'fixture.txt',901,901)");
                var jobs = new IndexJobService(jdbc);
                long qaId = new AnswerHistoryRepository(jdbc).save(901, "fixture question", "fixture answer [1]",
                        "deepseek-chat", 12, false, java.util.List.of(new Citation(901, "Task six test", 901,
                                "v1", "verified chunk", 1, 1, 1, "901-0-hash")));
                assertThat(jdbc.queryForObject("SELECT refused FROM rag_qa_record WHERE id=?", Boolean.class, qaId)).isFalse();
                assertThat(jdbc.queryForObject("SELECT quote FROM rag_qa_citation WHERE qa_id=?", String.class, qaId))
                        .isEqualTo("verified chunk");
                long refusedId = new AnswerHistoryRepository(jdbc).save(901, "unsupported question", "no evidence",
                        "deepseek-chat", 0, true, null);
                assertThat(jdbc.queryForObject("SELECT refused FROM rag_qa_record WHERE id=?", Boolean.class, refusedId)).isTrue();

                long first = jobs.enqueue(901);
                assertThatThrownBy(() -> jobs.enqueue(901)).isInstanceOf(IllegalStateException.class);
                jobs.claim(first);
                jobs.fail(first, "safe summary");
                assertThat(jobs.retry(first)).isEqualTo(first);
                assertThatThrownBy(() -> jobs.enqueue(901)).isInstanceOf(IllegalStateException.class);
                assertThat(jdbc.queryForObject("SELECT retry_count FROM rag_index_job WHERE id=?", Integer.class, first)).isEqualTo(1);
                assertThat(jdbc.queryForObject("SELECT status FROM rag_index_job WHERE id=?", String.class, first)).isEqualTo("PENDING");
                var claimed = jobs.claim(first);
                assertThat(claimed).isEqualTo(new IndexJobService.Job(first, 901, 1));
                assertThat(jobs.claim(first)).isNull();
                jobs.complete(first, 901, new DocumentChunker(30, 0).chunk(
                        new cn.edu.archive.rag.parse.ParsedDocument(java.util.List.of(
                                new cn.edu.archive.rag.parse.ParsedBlock("verified chunk", 1, 1)))));
                assertThat(jdbc.queryForObject("SELECT status FROM rag_index_job WHERE id=?", String.class, first)).isEqualTo("SUCCEEDED");
                assertThat(jdbc.queryForObject("SELECT content_hash FROM rag_chunk_metadata WHERE version_id=901", String.class))
                        .isEqualTo("16ef4f53bd7d8a2c6d37e6801016a712f863ebd51c6862e9c8c9b6de01629c92");
                assertThatThrownBy(() -> jobs.retry(first)).isInstanceOf(IllegalStateException.class);
                long second = jobs.enqueue(901);
                jobs.claim(second);
                jobs.fail(second, null);
                assertThat(jdbc.queryForObject("SELECT error_summary FROM rag_index_job WHERE id=?", String.class, second))
                        .isEqualTo("Document indexing failed");
            } finally {
                admin.createStatement().execute("DROP DATABASE " + schema);
            }
        }
    }
}
