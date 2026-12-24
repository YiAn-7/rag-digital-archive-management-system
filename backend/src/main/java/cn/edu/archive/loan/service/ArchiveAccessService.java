package cn.edu.archive.loan.service;

import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ArchiveAccessService {
    private final JdbcTemplate jdbc;
    public ArchiveAccessService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public AccessDecision canRead(long userId, long archiveId, Long versionId, Instant instant) {
        List<Integer> enabled = jdbc.query("SELECT enabled FROM sys_user WHERE id=?", (rs, n) -> rs.getBoolean(1) ? 1 : 0, userId);
        if (enabled.isEmpty() || enabled.get(0) == 0) return new AccessDecision(false, "USER_DISABLED_OR_MISSING");
        List<ArchiveRow> archives = jdbc.query("SELECT status,current_version_id FROM archive WHERE id=?", (rs, n) -> new ArchiveRow(rs.getString(1), (Long) rs.getObject(2)), archiveId);
        if (archives.isEmpty()) return new AccessDecision(false, "ARCHIVE_MISSING");
        ArchiveRow archive = archives.get(0);
        if (!"AVAILABLE".equals(archive.status)) return new AccessDecision(false, "ARCHIVE_UNAVAILABLE");
        Long requested = versionId == null ? archive.currentVersionId : versionId;
        if (requested == null) return new AccessDecision(false, "VERSION_MISSING");
        Integer validVersion = jdbc.queryForObject("SELECT COUNT(*) FROM archive_version WHERE id=? AND archive_id=? AND status IN ('AVAILABLE','SUPERSEDED')", Integer.class, requested, archiveId);
        if (validVersion == 0) return new AccessDecision(false, "VERSION_UNAVAILABLE");
        Integer grants = jdbc.queryForObject("SELECT COUNT(*) FROM archive_grant WHERE user_id=? AND archive_id=? AND (version_id IS NULL OR version_id=?) AND revoked_at IS NULL AND starts_at<=? AND expires_at>?", Integer.class, userId, archiveId, requested, java.sql.Timestamp.from(instant), java.sql.Timestamp.from(instant));
        return grants > 0 ? new AccessDecision(true, "GRANTED") : new AccessDecision(false, "NO_ACTIVE_GRANT");
    }
    private record ArchiveRow(String status, Long currentVersionId) { }
    public record AccessDecision(boolean allowed, String reason) { }
}
