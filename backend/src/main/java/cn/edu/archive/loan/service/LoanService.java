package cn.edu.archive.loan.service;

import cn.edu.archive.auth.model.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LoanService {
    private final JdbcTemplate jdbc;
    public LoanService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public long request(long archiveId, Long versionId, String reason, Long renewalOf, CurrentUser user) {
        requireEmployee(user);
        Map<String,Object> archive = archive(archiveId);
        if (!"AVAILABLE".equals(archive.get("status"))) throw conflict();
        Long selected = versionId == null ? (Long) archive.get("current_version_id") : versionId;
        if (selected == null || jdbc.queryForObject("SELECT COUNT(*) FROM archive_version WHERE id=? AND archive_id=? AND status IN ('AVAILABLE','SUPERSEDED')", Integer.class, selected, archiveId) == 0) throw conflict();
        if (renewalOf != null) {
            lockLoan(renewalOf);
            if (jdbc.queryForObject("SELECT COUNT(*) FROM loan_request WHERE id=? AND user_id=? AND archive_id=? AND status IN ('ACTIVE','RETURNED')", Integer.class, renewalOf,user.id(),archiveId) != 1) throw conflict();
            // The parent row lock serializes renewal attempts. FOR UPDATE makes this child check see the latest committed child.
            List<Map<String,Object>> existingRenewals=jdbc.queryForList("SELECT l.id FROM loan_request l LEFT JOIN archive_grant g ON g.loan_id=l.id WHERE l.renewal_of=? AND (l.status IN ('PENDING_LEADER','PENDING_ADMIN') OR (l.status='ACTIVE' AND g.revoked_at IS NULL AND g.expires_at>CURRENT_TIMESTAMP(6))) FOR UPDATE",renewalOf);
            if(!existingRenewals.isEmpty()) throw conflict();
        }
        jdbc.update("INSERT INTO loan_request(user_id,archive_id,version_id,renewal_of,reason,status) VALUES(?,?,?,?,?,'PENDING_LEADER')",user.id(),archiveId,selected,renewalOf,reason);
        long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        audit(id,"REQUEST",user.id(),reason);
        return id;
    }

    @Transactional
    public void leaderDecision(long id, boolean approved, String comment, CurrentUser user) {
        requireRole(user,"DEPARTMENT_LEADER"); Map<String,Object> loan=lockLoan(id);
        if (!"PENDING_LEADER".equals(loan.get("status"))) throw conflict();
        Long department = jdbc.queryForObject("SELECT department_id FROM sys_user WHERE id=?", Long.class, loan.get("user_id"));
        if (department == null || !department.equals(user.departmentId())) throw new AccessDeniedException("department mismatch");
        decide(id,"LEADER",approved ? "APPROVE":"REJECT",user,comment);
        updateStatus(id, approved ? "PENDING_ADMIN":"REJECTED_LEADER", loan);
    }

    @Transactional
    public void grant(long id, Instant startsAt, Instant expiresAt, String comment, CurrentUser user) {
        requireAdmin(user); Map<String,Object> loan=lockLoan(id);
        if (!"PENDING_ADMIN".equals(loan.get("status"))) throw conflict();
        Instant now=Instant.now(); if(startsAt==null || expiresAt==null || !expiresAt.isAfter(startsAt) || !expiresAt.isAfter(now)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        decide(id,"ADMIN","APPROVE",user,comment);
        jdbc.update("INSERT INTO archive_grant(loan_id,user_id,archive_id,version_id,starts_at,expires_at) VALUES(?,?,?,?,?,?)",id,loan.get("user_id"),loan.get("archive_id"),loan.get("version_id"),java.sql.Timestamp.from(startsAt),java.sql.Timestamp.from(expiresAt));
        updateStatus(id,"ACTIVE",loan);
    }

    @Transactional
    public void reject(long id,String comment,CurrentUser user) {
        requireAdmin(user); Map<String,Object> loan=lockLoan(id);
        if (!"PENDING_ADMIN".equals(loan.get("status"))) throw conflict();
        decide(id,"ADMIN","REJECT",user,comment); updateStatus(id,"REJECTED_ADMIN",loan);
    }

    @Transactional
    public void returnLoan(long id,CurrentUser user) {
        Map<String,Object> loan=lockLoan(id); if (!((Long)loan.get("user_id")).equals(user.id())) throw new AccessDeniedException("loan owner required");
        if (!"ACTIVE".equals(loan.get("status"))) throw conflict();
        jdbc.update("UPDATE archive_grant SET revoked_at=CURRENT_TIMESTAMP(6),revoked_by=? WHERE loan_id=? AND revoked_at IS NULL",user.id(),id);
        updateStatus(id,"RETURNED",loan); audit(id,"RETURN",user.id(),null);
    }

    @Transactional
    public void revoke(long id,String comment,CurrentUser user) {
        requireAdmin(user); Map<String,Object> loan=lockLoan(id); if (!"ACTIVE".equals(loan.get("status"))) throw conflict();
        jdbc.update("UPDATE archive_grant SET revoked_at=CURRENT_TIMESTAMP(6),revoked_by=? WHERE loan_id=? AND revoked_at IS NULL",user.id(),id);
        updateStatus(id,"RETURNED",loan); audit(id,"REVOKE",user.id(),comment);
    }

    public List<Map<String,Object>> mine(CurrentUser user) { return jdbc.queryForList("SELECT l.id,l.archive_id AS archiveId,a.title,l.version_id AS versionId,l.renewal_of AS renewalOf,l.reason,CASE WHEN l.status='ACTIVE' AND g.expires_at<=CURRENT_TIMESTAMP(6) THEN 'EXPIRED' ELSE l.status END AS status,l.row_version AS rowVersion,l.created_at AS createdAt,g.expires_at AS expiresAt,la.decision AS leaderDecision,la.comment AS leaderComment,aa.decision AS adminDecision,aa.comment AS adminComment FROM loan_request l JOIN archive a ON a.id=l.archive_id LEFT JOIN archive_grant g ON g.loan_id=l.id LEFT JOIN loan_approval la ON la.loan_id=l.id AND la.stage='LEADER' LEFT JOIN loan_approval aa ON aa.loan_id=l.id AND aa.stage='ADMIN' WHERE l.user_id=? ORDER BY l.id DESC",user.id()); }
    public List<Map<String,Object>> inbox(String stage,CurrentUser user) {
        if(!"LEADER".equals(stage) && !"ADMIN".equals(stage)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if("LEADER".equals(stage)) { requireRole(user,"DEPARTMENT_LEADER"); return jdbc.queryForList("SELECT l.id,l.user_id AS userId,u.username,l.archive_id AS archiveId,a.title,l.reason,l.status,l.row_version AS rowVersion FROM loan_request l JOIN sys_user u ON u.id=l.user_id JOIN archive a ON a.id=l.archive_id WHERE l.status='PENDING_LEADER' AND u.department_id=? ORDER BY l.created_at",user.departmentId()); }
        requireAdmin(user); return jdbc.queryForList("SELECT l.id,l.user_id AS userId,u.username,l.archive_id AS archiveId,a.title,l.reason,l.status,l.row_version AS rowVersion FROM loan_request l JOIN sys_user u ON u.id=l.user_id JOIN archive a ON a.id=l.archive_id WHERE l.status='PENDING_ADMIN' ORDER BY l.created_at");
    }
    private void decide(long id,String stage,String decision,CurrentUser user,String comment) { jdbc.update("INSERT INTO loan_approval(loan_id,stage,decision,approver_id,comment) VALUES(?,?,?,?,?)",id,stage,decision,user.id(),comment); audit(id,stage+"_"+decision,user.id(),comment); }
    private Map<String,Object> lockLoan(long id) { List<Map<String,Object>> rows=jdbc.queryForList("SELECT id,user_id,archive_id,version_id,status,row_version FROM loan_request WHERE id=? FOR UPDATE",id); if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND); return rows.get(0); }
    private Map<String,Object> archive(long id) { List<Map<String,Object>> rows=jdbc.queryForList("SELECT id,status,current_version_id FROM archive WHERE id=?",id); if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND); return rows.get(0); }
    private void updateStatus(long id,String status,Map<String,Object> loan) { if(jdbc.update("UPDATE loan_request SET status=?,row_version=row_version+1 WHERE id=? AND row_version=?",status,id,loan.get("row_version"))!=1) throw conflict(); }
    private void audit(long id,String event,long userId,String comment) { jdbc.update("INSERT INTO loan_audit(loan_id,event,actor_id,detail) VALUES(?,?,?,?)",id,event,userId,comment); }
    private void requireEmployee(CurrentUser user) { if (!user.roles().contains("EMPLOYEE")) throw new AccessDeniedException("employee role required"); }
    private void requireAdmin(CurrentUser user) { if (!user.roles().contains("ARCHIVE_ADMIN") && !user.roles().contains("SYSTEM_ADMIN")) throw new AccessDeniedException("archive role required"); }
    private void requireRole(CurrentUser user,String role) { if(!user.roles().contains(role)) throw new AccessDeniedException("role required"); }
    private ResponseStatusException conflict() { return new ResponseStatusException(HttpStatus.CONFLICT); }
}
