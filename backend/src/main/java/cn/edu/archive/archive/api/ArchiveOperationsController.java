package cn.edu.archive.archive.api;

import cn.edu.archive.archive.service.InventoryService;
import cn.edu.archive.audit.AuditService;
import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.common.trace.TraceIdFilter;
import cn.edu.archive.rag.index.IndexJobService;
import cn.edu.archive.rag.index.IndexJobWorker;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasAnyRole('SYSTEM_ADMIN','ARCHIVE_ADMIN')")
@RequestMapping("/api/v1/admin/operations")
public class ArchiveOperationsController {
    private final InventoryService inventory;
    private final IndexJobService jobs;
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final IndexJobWorker worker;
    public ArchiveOperationsController(InventoryService inventory, IndexJobService jobs, JdbcTemplate jdbc,AuditService audit,IndexJobWorker worker) {
        this.inventory = inventory; this.jobs = jobs; this.jdbc = jdbc;this.audit=audit;this.worker=worker;
    }

    @GetMapping("/index-jobs")
    public List<Map<String, Object>> indexJobs(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        if (page < 0 || size < 1 || size > 100) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        return jdbc.queryForList("SELECT j.id,j.version_id AS versionId,j.status,j.retry_count AS retryCount,j.error_summary AS errorSummary,"
                + "j.created_at AS createdAt,j.started_at AS startedAt,j.finished_at AS finishedAt,a.id AS archiveId,a.title "
                + "FROM rag_index_job j JOIN archive_version v ON v.id=j.version_id JOIN archive a ON a.id=v.archive_id "
                + "ORDER BY j.id DESC LIMIT ? OFFSET ?", size, (long) page * size);
    }

    @PostMapping("/index-jobs/{jobId}/retry")
    public Map<String, Long> retry(@PathVariable long jobId,Authentication authentication,HttpServletRequest request) { long retried=jobs.retry(jobId);record(authentication,"INDEX_JOB_RETRY","RAG_INDEX_JOB",jobId,request);worker.submit(retried);return Map.of("jobId", retried); }

    @GetMapping("/inventory")
    public List<Map<String, Object>> inventory(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) { return inventory.recent(page, size); }

    @PostMapping("/inventory")
    public Map<String, Long> record(@Valid @RequestBody InventoryRequest request, Authentication authentication,HttpServletRequest servletRequest) {
        CurrentUser user = (CurrentUser) authentication.getPrincipal();
        long id=inventory.record(request.archiveId(), request.versionId(), request.checkType(),request.result(), request.note(), user);
        record(authentication,"ARCHIVE_INVENTORY","INVENTORY",id,servletRequest);return Map.of("id",id);
    }

    private void record(Authentication authentication,String action,String target,long id,HttpServletRequest request){CurrentUser user=(CurrentUser)authentication.getPrincipal();audit.record(user.id(),action,target,id,"SUCCESS",java.util.Objects.toString(request.getAttribute(TraceIdFilter.ATTRIBUTE),"inventory-operation"));}

    public record InventoryRequest(long archiveId, Long versionId, @NotBlank String checkType,
                                   @NotBlank String result, @Size(max = 1000) String note) { }
}
