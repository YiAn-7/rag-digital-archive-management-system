package cn.edu.archive.archive.service;

import cn.edu.archive.auth.model.CurrentUser;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InventoryService {
    private final JdbcTemplate jdbc;
    public InventoryService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public long record(long archiveId, Long versionId, String checkType, String result, String note, CurrentUser actor) {
        if (!hasRole(actor, "ARCHIVE_ADMIN", "SYSTEM_ADMIN")) throw new AccessDeniedException("archive role required");
        if (archiveId < 1 || versionId != null && versionId < 1
                || !List.of("INVENTORY", "EXCEPTION").contains(checkType)
                || !List.of("OK", "MISSING", "DAMAGED", "MISMATCH").contains(result)
                || note != null && note.length() > 1000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Integer archiveExists = jdbc.queryForObject("SELECT COUNT(*) FROM archive WHERE id=?", Integer.class, archiveId);
        if (archiveExists == null || archiveExists == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (versionId != null) {
            Integer versionExists = jdbc.queryForObject("SELECT COUNT(*) FROM archive_version WHERE id=? AND archive_id=?",
                    Integer.class, versionId, archiveId);
            if (versionExists == null || versionExists == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        jdbc.update("INSERT INTO archive_inventory_check(archive_id,version_id,check_type,result,note,actor_id) VALUES(?,?,?,?,?,?)",
                archiveId, versionId, checkType, result, note, actor.id());
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public List<Map<String, Object>> recent(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return jdbc.queryForList("SELECT i.id,i.archive_id AS archiveId,a.title,i.version_id AS versionId,i.check_type AS checkType,"
                + "i.result,i.note,i.actor_id AS actorId,u.username AS actor,i.created_at AS createdAt "
                + "FROM archive_inventory_check i JOIN archive a ON a.id=i.archive_id JOIN sys_user u ON u.id=i.actor_id "
                + "ORDER BY i.id DESC LIMIT ? OFFSET ?", size, (long) page * size);
    }

    private boolean hasRole(CurrentUser user, String... allowed) {
        return user != null && user.roles() != null && user.roles().stream().anyMatch(role -> java.util.Arrays.asList(allowed).contains(role));
    }
}
