package cn.edu.archive.archive.api;

import cn.edu.archive.archive.model.ArchiveStatus;
import cn.edu.archive.archive.model.ArchiveVersion;
import cn.edu.archive.archive.model.ArchivePage;
import cn.edu.archive.archive.service.ArchiveService;
import cn.edu.archive.auth.model.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.validation.annotation.Validated;

@RestController
@Validated
@RequestMapping("/api/v1/archives")
public class ArchiveController {
    private final ArchiveService service;
    public ArchiveController(ArchiveService service) { this.service=service; }
    @GetMapping public ArchivePage<Map<String,Object>> list(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size) { return service.list(q,page,size); }
    @GetMapping("/{id}") public Map<String,Object> detail(@PathVariable long id) { return service.detail(id); }
    @PostMapping public Map<String,Long> create(@Valid @RequestBody Metadata body, Authentication auth) { return Map.of("id",service.create(body.title(),body.description(),body.category(),user(auth))); }
    @PutMapping("/{id}") public void update(@PathVariable long id,@Valid @RequestBody Metadata body,@RequestParam long rowVersion,Authentication auth) { service.update(id,body.title(),body.description(),body.category(),rowVersion,user(auth)); }
    @PostMapping("/{id}/versions") public ArchiveVersion upload(@PathVariable long id,@RequestPart("file") MultipartFile file,Authentication auth) { return service.upload(id,file,user(auth)); }
    @PostMapping("/{id}/submit-review") public void submit(@PathVariable long id,Authentication auth) { service.submit(id,user(auth)); }
    @PostMapping("/{id}/approve") public void approve(@PathVariable long id,@RequestParam long versionId,Authentication auth) { service.approve(id,versionId,user(auth)); }
    @PatchMapping("/{id}/status") public void status(@PathVariable long id,@RequestBody StatusBody body,Authentication auth) { service.changeStatus(id,body.status(),user(auth)); }
    private CurrentUser user(Authentication authentication) { return (CurrentUser)authentication.getPrincipal(); }
    public record Metadata(@NotBlank @Size(max=200) String title,@Size(max=4000) String description,@Size(max=100) String category) { }
    public record StatusBody(ArchiveStatus status) { }
}
