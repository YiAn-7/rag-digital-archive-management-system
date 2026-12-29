package cn.edu.archive.rag.answer;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AnswerHistoryRepository {
    private final JdbcTemplate jdbc;
    public AnswerHistoryRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public long save(long userId, String question, String answer, String modelId, long durationMillis,
            boolean refused, List<Citation> citations) {
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO rag_qa_record(user_id,question,answer,model_id,duration_ms,refused) VALUES(?,?,?,?,?,?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, userId);
            statement.setString(2, question);
            statement.setString(3, answer);
            statement.setString(4, modelId);
            statement.setLong(5, durationMillis);
            statement.setBoolean(6, refused);
            return statement;
        }, keys);
        long recordId = keys.getKey().longValue();
        if (citations != null) {
            for (Citation citation : citations) {
                jdbc.update("INSERT INTO rag_qa_citation(qa_id,archive_id,version_id,chunk_id,quote,page_number,paragraph_start,paragraph_end) VALUES(?,?,?,?,?,?,?,?)",
                        recordId, citation.archiveId(), citation.versionId(), citation.chunkId(), citation.quote(),
                        citation.pageNumber(), citation.paragraphStart(), citation.paragraphEnd());
            }
        }
        return recordId;
    }
}
