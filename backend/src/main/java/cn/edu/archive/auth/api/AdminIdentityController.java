package cn.edu.archive.auth.api;

import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.audit.AuditService;
import cn.edu.archive.common.trace.TraceIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasRole('SYSTEM_ADMIN')")
@RequestMapping("/api/v1/admin")
public class AdminIdentityController {
    private final JdbcTemplate jdbc;
    private final AuditService audit;
    public AdminIdentityController(JdbcTemplate jdbc,AuditService audit) { this.jdbc = jdbc;this.audit=audit; }

    @GetMapping("/users")
    public List<Map<String, Object>> users() {
        return jdbc.queryForList("SELECT u.id,u.username,u.enabled,u.department_id AS departmentId,d.name AS department,"
                + "GROUP_CONCAT(r.code ORDER BY r.code) AS roles FROM sys_user u LEFT JOIN sys_department d ON d.id=u.department_id "
                + "LEFT JOIN sys_user_role ur ON ur.user_id=u.id LEFT JOIN sys_role r ON r.id=ur.role_id "
                + "GROUP BY u.id,u.username,u.enabled,u.department_id,d.name ORDER BY u.id");
    }

    @GetMapping("/roles")
    public List<Map<String, Object>> roles() {
        return jdbc.queryForList("SELECT r.id,r.code,r.name,COUNT(DISTINCT ur.user_id) AS userCount "
                + "FROM sys_role r LEFT JOIN sys_user_role ur ON ur.role_id=r.id GROUP BY r.id,r.code,r.name ORDER BY r.id");
    }

    @GetMapping("/departments")
    public List<Map<String,Object>> departments(){return jdbc.queryForList("SELECT id,name,parent_id AS parentId FROM sys_department ORDER BY id");}

    @PatchMapping("/users/{userId}/enabled")
    @Transactional
    public void enabled(@PathVariable long userId, @Valid @RequestBody EnabledRequest request, Authentication authentication,HttpServletRequest servletRequest) {
        CurrentUser actor = (CurrentUser) authentication.getPrincipal();
        if (actor.id() == userId && !request.enabled()) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT);
        Integer changed = jdbc.update("UPDATE sys_user SET enabled=? WHERE id=?", request.enabled(), userId);
        if (changed == 0) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        record(actor,"USER_ENABLED_CHANGE",userId,servletRequest);
    }

    @PatchMapping("/users/{userId}/department")
    @Transactional
    public void department(@PathVariable long userId,@RequestBody DepartmentRequest request,Authentication authentication,HttpServletRequest servletRequest){
        CurrentUser actor=(CurrentUser)authentication.getPrincipal();
        Integer userExists=jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE id=?",Integer.class,userId);
        if(userExists==0)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        if(request.departmentId()!=null){Integer departmentExists=jdbc.queryForObject("SELECT COUNT(*) FROM sys_department WHERE id=?",Integer.class,request.departmentId());if(departmentExists==0)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);}
        jdbc.update("UPDATE sys_user SET department_id=? WHERE id=?",request.departmentId(),userId);
        record(actor,"USER_DEPARTMENT_CHANGE",userId,servletRequest);
    }

    @PutMapping("/users/{userId}/roles")
    @Transactional
    public void roles(@PathVariable long userId, @Valid @RequestBody RoleAssignment request, Authentication authentication,HttpServletRequest servletRequest) {
        CurrentUser actor = (CurrentUser) authentication.getPrincipal();
        if (userId == actor.id() && !request.roleIds().contains(systemAdminRoleId())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT);
        }
        Integer userExists = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE id=?", Integer.class, userId);
        if (userExists == 0) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        Integer rolesFound = jdbc.queryForObject("SELECT COUNT(*) FROM sys_role WHERE id IN (" + placeholders(request.roleIds().size()) + ")",
                Integer.class, request.roleIds().toArray());
        if (rolesFound != request.roleIds().stream().distinct().count()) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        }
        jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", userId);
        request.roleIds().stream().distinct().forEach(roleId -> jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES(?,?)", userId, roleId));
        record(actor,"USER_ROLE_CHANGE",userId,servletRequest);
    }

    private long systemAdminRoleId() { return jdbc.queryForObject("SELECT id FROM sys_role WHERE code='SYSTEM_ADMIN'", Long.class); }
    private void record(CurrentUser actor,String action,long userId,HttpServletRequest request){audit.record(actor.id(),action,"USER",userId,"SUCCESS",java.util.Objects.toString(request.getAttribute(TraceIdFilter.ATTRIBUTE),"identity-change"));}
    private String placeholders(int count) { return String.join(",", java.util.Collections.nCopies(count, "?")); }
    public record EnabledRequest(boolean enabled) { }
    public record DepartmentRequest(Long departmentId) { public DepartmentRequest{if(departmentId!=null&&departmentId<1)throw new IllegalArgumentException("Department id is invalid");} }
    public record RoleAssignment(@NotEmpty List<Long> roleIds) {
        public RoleAssignment { if (roleIds == null || roleIds.stream().anyMatch(id -> id == null || id < 1)) throw new IllegalArgumentException("Role ids are invalid"); }
    }
}
