package cn.edu.archive.audit;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private final JdbcTemplate jdbc;
    public AuditService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public long record(Long actorId, String action, String targetType, Long targetId, String result, String traceId) {
        return recordWithCitations(actorId, action, targetType, targetId, result, traceId, List.of());
    }

    @Transactional
    public long recordWithCitations(Long actorId, String action, String targetType, Long targetId,
            String result, String traceId, List<String> citationIds) {
        if (action == null || !action.matches("[A-Z_]{2,64}") || targetType == null
                || !targetType.matches("[A-Z_]{2,48}") || result == null
                || !List.of("SUCCESS", "DENIED", "FAILED").contains(result)
                || traceId == null || traceId.isBlank() || traceId.length() > 64) {
            throw new IllegalArgumentException("Audit event is invalid");
        }
        var keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(
                    "INSERT INTO sys_audit_event(actor_id,action,target_type,target_id,result,trace_id) VALUES(?,?,?,?,?,?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
            if (actorId == null) statement.setNull(1, java.sql.Types.BIGINT); else statement.setLong(1, actorId);
            statement.setString(2, action); statement.setString(3, targetType);
            if (targetId == null) statement.setNull(4, java.sql.Types.BIGINT); else statement.setLong(4, targetId);
            statement.setString(5, result); statement.setString(6, traceId);
            return statement;
        }, keys);
        long id = keys.getKey().longValue();
        if (citationIds != null) citationIds.stream().filter(value -> value != null && !value.isBlank()).distinct()
                .forEach(value -> jdbc.update("INSERT INTO sys_audit_citation(event_id,chunk_id) VALUES(?,?)", id, value));
        return id;
    }

    public List<Map<String, Object>> search(Long actorId, String action, String targetType, Long targetId,
            Instant from, Instant to, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (from != null && to != null && !to.isAfter(from))) {
            throw new IllegalArgumentException("Audit search filter is invalid");
        }
        return jdbc.queryForList("SELECT e.id,e.actor_id AS actorId,u.username,e.action,e.target_type AS targetType,"
                + "e.target_id AS targetId,e.result,e.trace_id AS traceId,e.created_at AS createdAt "
                + "FROM sys_audit_event e LEFT JOIN sys_user u ON u.id=e.actor_id "
                + "WHERE (? IS NULL OR e.actor_id=?) AND (? IS NULL OR e.action=?) "
                + "AND (? IS NULL OR e.target_type=?) AND (? IS NULL OR e.target_id=?) "
                + "AND (? IS NULL OR e.created_at>=?) AND (? IS NULL OR e.created_at<?) "
                + "ORDER BY e.id DESC LIMIT ? OFFSET ?", actorId, actorId, action, action, targetType, targetType,
                targetId, targetId, timestamp(from), timestamp(from), timestamp(to), timestamp(to), size, (long) page * size);
    }

    public List<String> citations(long eventId) {
        return jdbc.query("SELECT chunk_id FROM sys_audit_citation WHERE event_id=? ORDER BY chunk_id",
                (rs, row) -> rs.getString(1), eventId);
    }

    private java.sql.Timestamp timestamp(Instant value) { return value == null ? null : java.sql.Timestamp.from(value); }
}
