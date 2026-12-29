package cn.edu.archive.archive.service;

import cn.edu.archive.archive.model.ArchiveStatus;
import cn.edu.archive.archive.model.ArchiveVersion;
import cn.edu.archive.archive.model.ArchivePage;
import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.rag.index.IndexJobService;
import cn.edu.archive.rag.index.IndexJobWorker;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ArchiveService {
    private final JdbcTemplate jdbc;
    private final ArchiveFileStorage storage;
    private final IndexJobService indexJobs;
    private final IndexJobWorker indexWorker;
    @Autowired public ArchiveService(JdbcTemplate jdbc,ArchiveFileStorage storage,IndexJobService indexJobs,IndexJobWorker indexWorker){this.jdbc=jdbc;this.storage=storage;this.indexJobs=indexJobs;this.indexWorker=indexWorker;}
    public ArchiveService(JdbcTemplate jdbc,ArchiveFileStorage storage){this.jdbc=jdbc;this.storage=storage;this.indexJobs=null;this.indexWorker=null;}

    @Transactional
    public long create(String title, String description, String category, CurrentUser user) {
        requireAdmin(user);
        jdbc.update("INSERT INTO archive(title,description,category,created_by) VALUES(?,?,?,?)", title, description, category, user.id());
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
    @Transactional
    public void update(long id, String title, String description, String category, long rowVersion, CurrentUser user) {
        requireAdmin(user); requireDraft(id);
        if (jdbc.update("UPDATE archive SET title=?,description=?,category=?,row_version=row_version+1 WHERE id=? AND row_version=?", title, description, category, id, rowVersion) != 1) throw conflict();
    }
    @Transactional
    public ArchiveVersion upload(long id, org.springframework.web.multipart.MultipartFile file, CurrentUser user) {
        requireAdmin(user); Map<String,Object> archive = lockArchive(id);
        if (!"DRAFT".equals(archive.get("status")) && !"AVAILABLE".equals(archive.get("status")) && !"MAINTENANCE".equals(archive.get("status"))) throw conflict();
        if (count("SELECT COUNT(*) FROM archive_version WHERE archive_id=? AND status IN ('DRAFT','PENDING_REVIEW')",id) != 0) throw conflict();
        ArchiveFileStorage.StagedFile stored = storage.prepare(file);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) { if (status != STATUS_COMMITTED) storage.discard(stored); }
        });
        jdbc.update("INSERT INTO archive_file(storage_key,sha256,size_bytes,media_type) VALUES(?,?,?,?)", stored.storageKey(), stored.sha256(), stored.sizeBytes(), stored.mediaType());
        long fileId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        Integer next = jdbc.queryForObject("SELECT COALESCE(MAX(version_number),0)+1 FROM archive_version WHERE archive_id=?", Integer.class, id);
        jdbc.update("INSERT INTO archive_version(archive_id,version_number,original_filename,file_id,uploaded_by) VALUES(?,?,?,?,?)", id, next, safeName(file.getOriginalFilename()), fileId, user.id());
        long versionId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("UPDATE archive SET row_version=row_version+1 WHERE id=?", id);
        storage.finalizeFile(stored);
        return jdbc.queryForObject("SELECT id,version_number,original_filename,status,created_at FROM archive_version WHERE id=?", (rs,n) -> new ArchiveVersion(rs.getLong(1),rs.getInt(2),rs.getString(3),rs.getString(4),rs.getTimestamp(5).toLocalDateTime()), versionId);
    }
    @Transactional
    public void submit(long id, CurrentUser user) {
        requireAdmin(user); lockArchive(id);
        if (count("SELECT COUNT(*) FROM archive_version WHERE archive_id=? AND status='DRAFT'", id) != 1
                || count("SELECT COUNT(*) FROM archive_version WHERE archive_id=? AND status='PENDING_REVIEW'",id) != 0) throw conflict();
        jdbc.update("UPDATE archive_version SET status='PENDING_REVIEW' WHERE archive_id=? AND status='DRAFT'",id);
        jdbc.update("UPDATE archive SET status='PENDING_REVIEW',row_version=row_version+1 WHERE id=?", id);
    }
    @Transactional
    public void approve(long id, long versionId, CurrentUser user) {
        requireAdmin(user); lockArchive(id);
        Long pending = jdbc.query("SELECT id FROM archive_version WHERE archive_id=? AND id=? AND status='PENDING_REVIEW' FOR UPDATE", rs -> rs.next() ? rs.getLong(1) : null, id,versionId);
        if (pending == null) throw conflict();
        jdbc.update("UPDATE archive_version SET status='REJECTED',reviewed_by=?,reviewed_at=NOW() WHERE archive_id=? AND status='PENDING_REVIEW' AND id<>?",user.id(),id,pending);
        jdbc.update("UPDATE archive_version SET status='SUPERSEDED',reviewed_by=?,reviewed_at=NOW() WHERE archive_id=? AND status='AVAILABLE'", user.id(), id);
        jdbc.update("UPDATE archive_version SET status='AVAILABLE',reviewed_by=?,reviewed_at=NOW() WHERE id=?", user.id(), pending);
        jdbc.update("UPDATE archive SET current_version_id=?,status='AVAILABLE',row_version=row_version+1 WHERE id=?", pending, id);
        if(indexJobs!=null&&indexWorker!=null){long jobId=indexJobs.enqueue(pending);TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCommit(){indexWorker.submit(jobId);}});}
    }
    @Transactional
    public void changeStatus(long id, ArchiveStatus status, CurrentUser user) {
        requireAdmin(user); Map<String,Object> a=lockArchive(id); String old=(String)a.get("status");
        boolean allowed = ("AVAILABLE".equals(old) && (status==ArchiveStatus.MAINTENANCE || status==ArchiveStatus.ARCHIVED)) || ("MAINTENANCE".equals(old) && (status==ArchiveStatus.AVAILABLE || status==ArchiveStatus.ARCHIVED));
        if (!allowed) throw conflict(); jdbc.update("UPDATE archive SET status=?,row_version=row_version+1 WHERE id=?",status.name(),id);
    }
    public ArchivePage<Map<String,Object>> list(String query, int page, int size) {
        if(page<0 || size<1 || size>100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        long offset=(long)page*size;
        String pattern="%"+(query==null?"":query)+"%";
        Long total=jdbc.queryForObject("SELECT COUNT(*) FROM archive WHERE title LIKE ?",Long.class,pattern);
        List<Map<String,Object>> records=jdbc.queryForList("SELECT id,title,description,category,status,current_version_id AS currentVersionId,created_at AS createdAt,row_version AS rowVersion FROM archive WHERE title LIKE ? ORDER BY updated_at DESC,id DESC LIMIT ? OFFSET ?",pattern,size,offset);
        return new ArchivePage<>(records,total==null?0:total,page,size);
    }
    public Map<String,Object> detail(long id) {
        Map<String,Object> result=one("SELECT id,title,description,category,status,current_version_id AS currentVersionId,created_at AS createdAt,row_version AS rowVersion FROM archive WHERE id=?",id);
        result.put("versions",jdbc.query("SELECT id,version_number AS versionNumber,original_filename AS filename,status,created_at AS createdAt FROM archive_version WHERE archive_id=? ORDER BY version_number DESC",(rs,n)->new ArchiveVersion(rs.getLong("id"),rs.getInt("versionNumber"),rs.getString("filename"),rs.getString("status"),rs.getTimestamp("createdAt").toLocalDateTime()),id));
        return result;
    }
    private void requireDraft(long id) { if (!"DRAFT".equals(lockArchive(id).get("status"))) throw conflict(); }
    private Map<String,Object> lockArchive(long id) { return one("SELECT id,status FROM archive WHERE id=? FOR UPDATE",id); }
    private Map<String,Object> one(String sql,Object id) { List<Map<String,Object>> rows=jdbc.queryForList(sql,id); if(rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND); return rows.get(0); }
    private int count(String sql,Object id) { return jdbc.queryForObject(sql,Integer.class,id); }
    private void requireAdmin(CurrentUser user) { if (!user.roles().contains("ARCHIVE_ADMIN") && !user.roles().contains("SYSTEM_ADMIN")) throw new AccessDeniedException("archive role required"); }
    private String safeName(String name) { return name == null ? "file" : name; }
    private ResponseStatusException conflict() { return new ResponseStatusException(HttpStatus.CONFLICT); }
}
