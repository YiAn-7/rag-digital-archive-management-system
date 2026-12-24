package cn.edu.archive.loan.api;

import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.loan.service.LoanService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequestMapping("/api/v1/loans")
public class LoanController {
    private final LoanService service;
    public LoanController(LoanService service) { this.service=service; }
    @PostMapping public Map<String,Long> request(@Valid @RequestBody Request body,Authentication auth) { return Map.of("id",service.request(body.archiveId(),body.versionId(),body.reason(),null,user(auth))); }
    @PostMapping("/{id}/renewal") public Map<String,Long> renew(@PathVariable long id,@Valid @RequestBody Renewal body,Authentication auth) { return Map.of("id",service.request(body.archiveId(),body.versionId(),body.reason(),id,user(auth))); }
    @PostMapping("/{id}/leader-decision") public void leaderDecision(@PathVariable long id,@Valid @RequestBody Decision body,Authentication auth) { service.leaderDecision(id,body.approved(),body.comment(),user(auth)); }
    @PostMapping("/{id}/grant") public void grant(@PathVariable long id,@Valid @RequestBody Grant body,Authentication auth) { service.grant(id,body.startsAt(),body.expiresAt(),body.comment(),user(auth)); }
    @PostMapping("/{id}/reject") public void reject(@PathVariable long id,@Valid @RequestBody Comment body,Authentication auth) { service.reject(id,body.comment(),user(auth)); }
    @PostMapping("/{id}/return") public void returnLoan(@PathVariable long id,Authentication auth) { service.returnLoan(id,user(auth)); }
    @PostMapping("/{id}/revoke") public void revoke(@PathVariable long id,@Valid @RequestBody Comment body,Authentication auth) { service.revoke(id,body.comment(),user(auth)); }
    @GetMapping("/mine") public List<Map<String,Object>> mine(Authentication auth) { return service.mine(user(auth)); }
    @GetMapping("/inbox") public List<Map<String,Object>> inbox(@RequestParam String stage,Authentication auth) { return service.inbox(stage,user(auth)); }
    private CurrentUser user(Authentication auth) { return (CurrentUser)auth.getPrincipal(); }
    public record Request(long archiveId,Long versionId,@NotBlank @Size(max=1000) String reason) { }
    public record Renewal(long archiveId,Long versionId,@NotBlank @Size(max=1000) String reason) { }
    public record Decision(boolean approved,@Size(max=1000) String comment) { }
    public record Grant(Instant startsAt,Instant expiresAt,@Size(max=1000) String comment) { }
    public record Comment(@Size(max=1000) String comment) { }
}
