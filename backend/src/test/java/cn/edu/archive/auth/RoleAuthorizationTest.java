package cn.edu.archive.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterAll;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Import(RoleAuthorizationTest.ManagementProbe.class)
class RoleAuthorizationTest extends AuthControllerTest {
    private static final String SCHEMA=newSchema();
    @DynamicPropertySource static void roleDatabase(DynamicPropertyRegistry properties) throws Exception { AuthControllerTest.database(properties,SCHEMA); }
    @AfterAll static void cleanupRoleDatabase() throws Exception { AuthControllerTest.cleanup(SCHEMA); }
    @RestController
    static class ManagementProbe {
        @GetMapping("/api/v1/admin/probe") @PreAuthorize("hasRole('SYSTEM_ADMIN')")
        public Map<String, String> probe() { return Map.of("status", "allowed"); }
    }
    @Test void rolesAreEnforcedAndReloadedForEveryRequest() throws Exception {
        for (String role : new String[]{"employee", "leader", "archive", "system"}) {
            String token = login("demo." + role);
            mvc.perform(get("/api/v1/admin/probe").header("Authorization", "Bearer " + token))
                .andExpect(status().is(role.equals("system") ? 200 : 403));
        }
        String token = login("demo.system");
        try {
            jdbc.update("DELETE FROM sys_user_role WHERE user_id=104");
            mvc.perform(get("/api/v1/admin/probe").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
            jdbc.update("UPDATE sys_user SET enabled=0 WHERE id=104");
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        } finally {
            jdbc.update("UPDATE sys_user SET enabled=1 WHERE id=104");
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES(104,104)");
        }
    }
}
