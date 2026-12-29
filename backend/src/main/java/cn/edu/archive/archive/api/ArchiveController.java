package cn.edu.archive.archive.api;

import cn.edu.archive.archive.model.ArchiveStatus;
import cn.edu.archive.archive.model.ArchiveVersion;
import cn.edu.archive.archive.model.ArchivePage;
import cn.edu.archive.archive.service.ArchiveService;
import cn.edu.archive.audit.AuditService;
import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.common.trace.TraceIdFilter;
import cn.edu.archive.config.RedisCacheConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.validation.annotation.Validated;

@RestController
@Validated
@RequestMapping("/api/v1/archives")
public class ArchiveController {
    private final ArchiveService service;
    private final AuditService audit;
    private final RedisCacheConfig cache;
    public ArchiveController(ArchiveService service, AuditService audit, RedisCacheConfig cache) { this.service=service; this.audit=audit; this.cache=cache; }
    @GetMapping public ArchivePage<Map<String,Object>> list(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size) { return cache.list(q,page,size); }
    @GetMapping("/{id}") public Map<String,Object> detail(@PathVariable long id) { return service.detail(id); }
    @PostMapping public Map<String,Long> create(@Valid @RequestBody Metadata body, Authentication auth,HttpServletRequest request) { long id=service.create(body.title(),body.description(),body.category(),user(auth));cache.invalidatePublicDirectory();record(auth,"ARCHIVE_CREATE","ARCHIVE",id,request);return Map.of("id",id); }
    @PutMapping("/{id}") public void update(@PathVariable long id,@Valid @RequestBody Metadata body,@RequestParam long rowVersion,Authentication auth,HttpServletRequest request) { service.update(id,body.title(),body.description(),body.category(),rowVersion,user(auth));cache.invalidatePublicDirectory();record(auth,"ARCHIVE_UPDATE","ARCHIVE",id,request); }
    @PostMapping("/{id}/versions") public ArchiveVersion upload(@PathVariable long id,@RequestPart("file") MultipartFile file,Authentication auth,HttpServletRequest request) { ArchiveVersion version=service.upload(id,file,user(auth));cache.invalidatePublicDirectory();record(auth,"ARCHIVE_VERSION_UPLOAD","ARCHIVE_VERSION",version.id(),request);return version; }
    @PostMapping("/{id}/submit-review") public void submit(@PathVariable long id,Authentication auth,HttpServletRequest request) { service.submit(id,user(auth));cache.invalidatePublicDirectory();record(auth,"ARCHIVE_SUBMIT_REVIEW","ARCHIVE",id,request); }
    @PostMapping("/{id}/approve") public void approve(@PathVariable long id,@RequestParam long versionId,Authentication auth,HttpServletRequest request) { service.approve(id,versionId,user(auth));cache.invalidatePublicDirectory();record(auth,"ARCHIVE_APPROVE","ARCHIVE_VERSION",versionId,request); }
    @PatchMapping("/{id}/status") public void status(@PathVariable long id,@RequestBody StatusBody body,Authentication auth,HttpServletRequest request) { service.changeStatus(id,body.status(),user(auth));cache.invalidatePublicDirectory();record(auth,"ARCHIVE_STATUS_CHANGE","ARCHIVE",id,request); }
    private CurrentUser user(Authentication authentication) { return (CurrentUser)authentication.getPrincipal(); }
    private void record(Authentication auth,String action,String target,long id,HttpServletRequest request){CurrentUser actor=user(auth);audit.record(actor.id(),action,target,id,"SUCCESS",(String)request.getAttribute(TraceIdFilter.ATTRIBUTE));}
    public record Metadata(@NotBlank @Size(max=200) String title,@Size(max=4000) String description,@Size(max=100) String category) { }
    public record StatusBody(ArchiveStatus status) { }
}
