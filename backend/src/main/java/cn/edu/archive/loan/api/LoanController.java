package cn.edu.archive.loan.api;

import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.audit.AuditService;
import cn.edu.archive.common.trace.TraceIdFilter;
import jakarta.servlet.http.HttpServletRequest;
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
    private final AuditService audit;
    public LoanController(LoanService service,AuditService audit) { this.service=service;this.audit=audit; }
    @PostMapping public Map<String,Long> request(@Valid @RequestBody Request body,Authentication auth,HttpServletRequest request) { long id=service.request(body.archiveId(),body.versionId(),body.reason(),null,user(auth));record(auth,"LOAN_REQUEST","LOAN",id,request);return Map.of("id",id); }
    @PostMapping("/{id}/renewal") public Map<String,Long> renew(@PathVariable long id,@Valid @RequestBody Renewal body,Authentication auth,HttpServletRequest request) { long child=service.request(body.archiveId(),body.versionId(),body.reason(),id,user(auth));record(auth,"LOAN_RENEWAL_REQUEST","LOAN",child,request);return Map.of("id",child); }
    @PostMapping("/{id}/leader-decision") public void leaderDecision(@PathVariable long id,@Valid @RequestBody Decision body,Authentication auth,HttpServletRequest request) { service.leaderDecision(id,body.approved(),body.comment(),user(auth));record(auth,"LOAN_LEADER_DECISION","LOAN",id,request); }
    @PostMapping("/{id}/grant") public void grant(@PathVariable long id,@Valid @RequestBody Grant body,Authentication auth,HttpServletRequest request) { service.grant(id,body.startsAt(),body.expiresAt(),body.comment(),user(auth));record(auth,"LOAN_GRANT","LOAN",id,request); }
    @PostMapping("/{id}/reject") public void reject(@PathVariable long id,@Valid @RequestBody Comment body,Authentication auth,HttpServletRequest request) { service.reject(id,body.comment(),user(auth));record(auth,"LOAN_REJECT","LOAN",id,request); }
    @PostMapping("/{id}/return") public void returnLoan(@PathVariable long id,Authentication auth,HttpServletRequest request) { service.returnLoan(id,user(auth));record(auth,"LOAN_RETURN","LOAN",id,request); }
    @PostMapping("/{id}/revoke") public void revoke(@PathVariable long id,@Valid @RequestBody Comment body,Authentication auth,HttpServletRequest request) { service.revoke(id,body.comment(),user(auth));record(auth,"LOAN_REVOKE","LOAN",id,request); }
    @GetMapping("/mine") public List<Map<String,Object>> mine(Authentication auth) { return service.mine(user(auth)); }
    @GetMapping("/inbox") public List<Map<String,Object>> inbox(@RequestParam String stage,Authentication auth) { return service.inbox(stage,user(auth)); }
    private CurrentUser user(Authentication auth) { return (CurrentUser)auth.getPrincipal(); }
    private void record(Authentication auth,String action,String target,long id,HttpServletRequest request){audit.record(user(auth).id(),action,target,id,"SUCCESS",(String)request.getAttribute(TraceIdFilter.ATTRIBUTE));}
    public record Request(long archiveId,Long versionId,@NotBlank @Size(max=1000) String reason) { }
    public record Renewal(long archiveId,Long versionId,@NotBlank @Size(max=1000) String reason) { }
    public record Decision(boolean approved,@Size(max=1000) String comment) { }
    public record Grant(Instant startsAt,Instant expiresAt,@Size(max=1000) String comment) { }
    public record Comment(@Size(max=1000) String comment) { }
}
