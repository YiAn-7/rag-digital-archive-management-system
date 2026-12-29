package cn.edu.archive.audit.api;

import cn.edu.archive.audit.AuditService;
import cn.edu.archive.auth.model.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasAnyRole('SYSTEM_ADMIN','ARCHIVE_ADMIN')")
@RequestMapping("/api/v1/admin/audit")
public class AuditController {
    private final AuditService audit;
    public AuditController(AuditService audit) { this.audit = audit; }

    @GetMapping
    public List<Map<String, Object>> search(Authentication authentication,
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) Long targetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        CurrentUser user = (CurrentUser) authentication.getPrincipal();
        if (actorId != null && !user.roles().contains("SYSTEM_ADMIN") && actorId != user.id()) {
            throw new org.springframework.security.access.AccessDeniedException("audit scope denied");
        }
        return audit.search(actorId, action, targetType, targetId, from, to, page, size);
    }

    @GetMapping("/{eventId}/citations")
    public List<String> citations(@PathVariable long eventId) { return audit.citations(eventId); }
}
