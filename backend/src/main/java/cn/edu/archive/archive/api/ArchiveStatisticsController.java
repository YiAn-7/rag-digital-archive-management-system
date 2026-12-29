package cn.edu.archive.archive.api;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasAnyRole('SYSTEM_ADMIN','ARCHIVE_ADMIN')")
@RequestMapping("/api/v1/admin/statistics")
public class ArchiveStatisticsController {
    private final JdbcTemplate jdbc;
    public ArchiveStatisticsController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping
    public Map<String, Object> statistics() {
        List<Map<String, Object>> statuses = jdbc.queryForList("SELECT status,COUNT(*) AS count FROM archive GROUP BY status ORDER BY status");
        List<Map<String, Object>> categories = jdbc.queryForList("SELECT COALESCE(category,'未分类') AS category,COUNT(*) AS count FROM archive GROUP BY category ORDER BY category");
        Integer pending = jdbc.queryForObject("SELECT COUNT(*) FROM loan_request WHERE status IN ('PENDING_LEADER','PENDING_ADMIN')", Integer.class);
        Integer active = jdbc.queryForObject("SELECT COUNT(*) FROM loan_request l JOIN archive_grant g ON g.loan_id=l.id WHERE l.status='ACTIVE' AND g.revoked_at IS NULL AND g.starts_at<=CURRENT_TIMESTAMP(6) AND g.expires_at>CURRENT_TIMESTAMP(6)", Integer.class);
        Integer overdue = jdbc.queryForObject("SELECT COUNT(*) FROM loan_request l JOIN archive_grant g ON g.loan_id=l.id WHERE l.status='ACTIVE' AND g.revoked_at IS NULL AND g.expires_at<=CURRENT_TIMESTAMP(6)", Integer.class);
        return Map.of("archiveStatuses", statuses, "categories", categories, "pendingApprovals", pending,
                "activeLoans", active, "overdueLoans", overdue);
    }
}
