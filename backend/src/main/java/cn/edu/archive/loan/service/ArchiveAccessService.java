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

    public List<AuthorizedVersion> authorizedVersions(long userId, Long requestedVersionId, Instant instant) {
        if (userId < 1 || instant == null || (requestedVersionId != null && requestedVersionId < 1)) return List.of();
        String versionClause = requestedVersionId == null
                ? "v.id=a.current_version_id AND v.status='AVAILABLE'"
                : "v.id=? AND v.status IN ('AVAILABLE','SUPERSEDED')";
        String sql = "SELECT DISTINCT a.id,v.id,a.title,CONCAT('v',v.version_number) "
                + "FROM sys_user u JOIN archive_grant g ON g.user_id=u.id "
                + "JOIN archive a ON a.id=g.archive_id JOIN archive_version v ON v.archive_id=a.id AND " + versionClause + " "
                + "WHERE u.id=? AND u.enabled=1 AND a.status='AVAILABLE' AND g.revoked_at IS NULL "
                + "AND g.starts_at<=? AND g.expires_at>? AND (g.version_id IS NULL OR g.version_id=v.id) "
                + "ORDER BY a.id,v.id";
        java.sql.Timestamp now = java.sql.Timestamp.from(instant);
        if (requestedVersionId == null) {
            return jdbc.query(sql, (rs, row) -> new AuthorizedVersion(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4)),
                    userId, now, now);
        }
        return jdbc.query(sql, (rs, row) -> new AuthorizedVersion(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4)),
                requestedVersionId, userId, now, now);
    }

    private record ArchiveRow(String status, Long currentVersionId) { }
    public record AccessDecision(boolean allowed, String reason) { }
    public record AuthorizedVersion(long archiveId, long versionId, String archiveName, String versionLabel) { }
}
