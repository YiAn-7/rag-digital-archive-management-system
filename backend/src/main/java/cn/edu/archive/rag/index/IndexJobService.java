package cn.edu.archive.rag.index;

import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import java.sql.Statement;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IndexJobService {
    private final JdbcTemplate jdbc;

    public IndexJobService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public long enqueue(long versionId) {
        try {
            var keys = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                var statement = connection.prepareStatement("INSERT INTO rag_index_job(version_id,status) VALUES(?,'PENDING')", Statement.RETURN_GENERATED_KEYS);
                statement.setLong(1, versionId);
                return statement;
            }, keys);
            return keys.getKey().longValue();
        } catch (DuplicateKeyException exception) {
            throw new IllegalStateException("An index job is already active for this version");
        }
    }

    @Transactional
    public long retry(long jobId) {
        Map<String, Object> job = jdbc.queryForMap("SELECT version_id,status FROM rag_index_job WHERE id=? FOR UPDATE", jobId);
        if (!"FAILED".equals(job.get("status"))) throw new IllegalStateException("Only failed index jobs can be retried");
        try {
            jdbc.update("UPDATE rag_index_job SET status='PENDING',retry_count=retry_count+1,error_summary=NULL,started_at=NULL,finished_at=NULL WHERE id=?", jobId);
            return jobId;
        } catch (DuplicateKeyException exception) {
            throw new IllegalStateException("An index job is already active for this version");
        }
    }

    @Transactional
    public Job claim(long jobId) {
        int updated = jdbc.update("UPDATE rag_index_job SET status='RUNNING',started_at=CURRENT_TIMESTAMP(6) WHERE id=? AND status='PENDING'", jobId);
        if (updated != 1) return null;
        return jdbc.queryForObject("SELECT id,version_id,retry_count FROM rag_index_job WHERE id=?",
                (rs, row) -> new Job(rs.getLong("id"), rs.getLong("version_id"), rs.getInt("retry_count")), jobId);
    }

    @Transactional
    public void complete(long jobId, long versionId, java.util.List<cn.edu.archive.rag.chunk.TextChunk> chunks) {
        jdbc.update("DELETE FROM rag_chunk_metadata WHERE version_id=?", versionId);
        for (var chunk : chunks) {
            jdbc.update("INSERT INTO rag_chunk_metadata(version_id,job_id,chunk_index,page_number,paragraph_start,paragraph_end,content_hash) VALUES(?,?,?,?,?,?,?)",
                    versionId, jobId, chunk.chunkIndex(), chunk.pageNumber(), chunk.paragraphStart(), chunk.paragraphEnd(), chunk.contentHash());
        }
        if (jdbc.update("UPDATE rag_index_job SET status='SUCCEEDED',error_summary=NULL,finished_at=CURRENT_TIMESTAMP(6) WHERE id=? AND version_id=? AND status='RUNNING'", jobId, versionId) != 1) {
            throw new IllegalStateException("Only a running index job can be completed");
        }
    }

    @Transactional
    public void fail(long jobId, String safeSummary) {
        String summary = safeSummary == null || safeSummary.isBlank() ? "Document indexing failed" : safeSummary.substring(0, Math.min(500, safeSummary.length()));
        int updated = jdbc.update("UPDATE rag_index_job SET status='FAILED',error_summary=?,finished_at=CURRENT_TIMESTAMP(6) WHERE id=? AND status IN ('PENDING','RUNNING')", summary, jobId);
        if (updated != 1) throw new IllegalStateException("Only an active index job can be failed");
    }

    public record Job(long id, long versionId, int retryCount) { }
}
