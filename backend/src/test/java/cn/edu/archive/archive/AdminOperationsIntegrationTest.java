package cn.edu.archive.archive;

import cn.edu.archive.auth.AuthControllerTest;
import java.sql.DriverManager;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminOperationsIntegrationTest extends AuthControllerTest {
    private static final String SCHEMA=newSchema();
    @DynamicPropertySource static void configureDatabase(DynamicPropertyRegistry properties)throws Exception{database(properties,SCHEMA);}
    @AfterAll static void cleanupDatabase()throws Exception{cleanup(SCHEMA);}

    @Test
    void limitsIdentityAndAuditToAdministratorsAndRecordsInventoryAndStatistics() throws Exception {
        String system=login("demo.system"),archiveAdmin=login("demo.archive"),employee=login("demo.employee");
        mvc.perform(get("/api/v1/admin/users").header("Authorization","Bearer "+employee))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/users").header("Authorization","Bearer "+system))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(5));
        mvc.perform(get("/api/v1/admin/roles").header("Authorization","Bearer "+system))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(4));
        mvc.perform(get("/api/v1/admin/departments").header("Authorization","Bearer "+system))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].name").value("综合档案部"));
        mvc.perform(patch("/api/v1/admin/users/101/department").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"departmentId\":100}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/admin/users/9999/department").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"departmentId\":100}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/admin/users/101/department").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/admin/users/101/department").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"departmentId\":0}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/admin/users/101/department").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"departmentId\":9999}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/admin/users/101/roles").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"roleIds\":[101]}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/admin/users/104/roles").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"roleIds\":[101]}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/v1/admin/users/101/enabled").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/admin/users/104/enabled").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/v1/admin/users/104/enabled").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/admin/users/101/roles").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"roleIds\":[9999]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/admin/users/9999/enabled").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/admin/users/104/roles").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"roleIds\":[104]}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/admin/users/101/roles").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"roleIds\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/admin/users/101/roles").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"roleIds\":[null]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/admin/users/101/roles").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"roleIds\":[0]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/admin/users/101/roles").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/admin/users/9999/roles").header("Authorization","Bearer "+system)
                .contentType(MediaType.APPLICATION_JSON).content("{\"roleIds\":[101]}"))
                .andExpect(status().isNotFound());
        jdbc.update("UPDATE sys_user SET enabled=1 WHERE id=101");

        jdbc.update("INSERT INTO archive(title,category,status,created_by) VALUES('Synthetic inventory sample','Policy','AVAILABLE',103)");
        long archiveId=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        jdbc.update("INSERT INTO archive_file(storage_key,sha256,size_bytes,media_type) VALUES(?,?,?,?)",UUID.randomUUID().toString(),"a".repeat(64),1,"text/plain");
        long fileId=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        jdbc.update("INSERT INTO archive_version(archive_id,version_number,original_filename,file_id,status,uploaded_by) VALUES(?,1,'synthetic.txt',?,'REJECTED',103)",archiveId,fileId);
        long versionId=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        jdbc.update("INSERT INTO rag_index_job(version_id,status,retry_count,error_summary) VALUES(?,'FAILED',0,'safe test failure')",versionId);
        long failedJob=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        mvc.perform(post("/api/v1/admin/operations/index-jobs/"+failedJob+"/retry").header("Authorization","Bearer "+archiveAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.jobId").value(failedJob));
        assertThat(jdbc.queryForObject("SELECT retry_count FROM rag_index_job WHERE id=?",Integer.class,failedJob)).isEqualTo(1);
        mvc.perform(post("/api/v1/admin/operations/inventory").header("Authorization","Bearer "+archiveAdmin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"archiveId\":"+archiveId+",\"checkType\":\"EXCEPTION\",\"result\":\"DAMAGED\",\"note\":\"synthetic test\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").isNumber());
        mvc.perform(get("/api/v1/admin/operations/inventory").header("Authorization","Bearer "+archiveAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].result").value("DAMAGED"));
        mvc.perform(get("/api/v1/admin/operations/index-jobs").header("Authorization","Bearer "+archiveAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isArray());
        mvc.perform(get("/api/v1/admin/statistics").header("Authorization","Bearer "+archiveAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.archiveStatuses").isArray())
                .andExpect(jsonPath("$.data.pendingApprovals").isNumber());
        mvc.perform(get("/api/v1/admin/audit").header("Authorization","Bearer "+archiveAdmin))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/audit").header("Authorization","Bearer "+archiveAdmin).param("actorId","101"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/audit").header("Authorization","Bearer "+system).param("actorId","101"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/audit").header("Authorization","Bearer "+employee))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/audit/999/citations").header("Authorization","Bearer "+system))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(get("/api/v1/admin/operations/inventory").header("Authorization","Bearer "+archiveAdmin).param("page","-1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/operations/index-jobs").header("Authorization","Bearer "+archiveAdmin).param("size","101"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/operations/index-jobs").header("Authorization","Bearer "+archiveAdmin).param("size","0"))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_event WHERE action='REQUEST_DENIED' AND result='DENIED'",Integer.class)).isGreaterThan(0);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM archive_inventory_check WHERE archive_id=?",Integer.class,archiveId)).isEqualTo(1);
    }
}
