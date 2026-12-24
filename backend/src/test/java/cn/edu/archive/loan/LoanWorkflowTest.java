package cn.edu.archive.loan;

import cn.edu.archive.auth.AuthControllerTest;
import java.sql.Timestamp;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterAll;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LoanWorkflowTest extends AuthControllerTest {
    @Autowired cn.edu.archive.loan.service.LoanService loans;
    private static final String SCHEMA=newSchema();
    @DynamicPropertySource static void loanDatabase(DynamicPropertyRegistry properties) throws Exception { AuthControllerTest.database(properties,SCHEMA); }
    @AfterAll static void cleanupLoanDatabase() throws Exception { AuthControllerTest.cleanup(SCHEMA); }
    @Autowired cn.edu.archive.loan.service.ArchiveAccessService access;
    private long availableArchive() {
        jdbc.update("INSERT INTO archive(title,created_by,status) VALUES('Loan fixture',103,'AVAILABLE')");
        long archive=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        jdbc.update("INSERT INTO archive_file(storage_key,sha256,size_bytes,media_type) VALUES(?,?,1,'text/plain')",java.util.UUID.randomUUID().toString(),"a".repeat(64));
        long file=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        jdbc.update("INSERT INTO archive_version(archive_id,version_number,original_filename,file_id,status,uploaded_by) VALUES(?,1,'fixture.txt',?,'AVAILABLE',103)",archive,file);
        long version=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        jdbc.update("UPDATE archive SET current_version_id=? WHERE id=?",version,archive);
        return archive;
    }
    private long request(String employee,String archive) throws Exception {
        String token=login(employee);
        String response=mvc.perform(post("/api/v1/loans").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"archiveId\":"+archive+",\"reason\":\"research\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).path("data").path("id").asLong();
    }
    @Test void leaderRejectionAndEmployeeApprovalAreRejected() throws Exception {
        long archive=availableArchive(), loan=request("demo.employee",Long.toString(archive));
        String employee=login("demo.employee"),leader=login("demo.leader");
        mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+employee).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+leader).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":false,\"comment\":\"denied\"}"))
            .andExpect(status().isOk());
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+login("demo.archive")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"startsAt\":\""+Instant.now()+"\",\"expiresAt\":\""+Instant.now().plusSeconds(3600)+"\"}"))
            .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+leader).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"))
            .andExpect(status().isConflict());
    }
    @Test void approvalsGrantReturnRenewalAndDuplicateDecisionsFollowStateMachine() throws Exception {
        long archive=availableArchive(), loan=request("demo.employee",Long.toString(archive));
        String leader=login("demo.leader"),admin=login("demo.archive"),employee=login("demo.employee");
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":\""+Instant.now()+"\",\"expiresAt\":\""+Instant.now().plusSeconds(3600)+"\"}"))
            .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+leader).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true,\"comment\":\"ok\"}"))
            .andExpect(status().isOk());
        mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+leader).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"))
            .andExpect(status().isConflict());
        String starts=Instant.now().minusSeconds(1).toString(), expires=Instant.now().plusSeconds(3600).toString();
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":\""+starts+"\",\"expiresAt\":\""+expires+"\",\"comment\":\"limited\"}"))
            .andExpect(status().isOk());
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":\""+starts+"\",\"expiresAt\":\""+expires+"\"}"))
            .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/loans/"+loan+"/return").header("Authorization","Bearer "+employee)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/loans/"+loan+"/return").header("Authorization","Bearer "+employee)).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/loans/"+loan+"/renewal").header("Authorization","Bearer "+employee).contentType(MediaType.APPLICATION_JSON).content("{\"archiveId\":"+archive+",\"reason\":\"renew\"}"))
            .andExpect(status().isOk());
        mvc.perform(get("/api/v1/loans/mine").header("Authorization","Bearer "+employee)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));
    }
    @Test void adminCanRejectAndArchivedSourceCannotBeRequested() throws Exception {
        long archive=availableArchive(), loan=request("demo.employee",Long.toString(archive)); String leader=login("demo.leader"),admin=login("demo.archive");
        mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+leader).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"));
        mvc.perform(post("/api/v1/loans/"+loan+"/reject").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"no\"}"))
            .andExpect(status().isOk());
        jdbc.update("UPDATE archive SET status='ARCHIVED' WHERE id=?",archive);
        mvc.perform(post("/api/v1/loans").header("Authorization","Bearer "+login("demo.employee")).contentType(MediaType.APPLICATION_JSON).content("{\"archiveId\":"+archive+",\"reason\":\"research\"}"))
            .andExpect(status().isConflict());
    }
    @Test void grantAccessHonorsUserVersionExpiryRevocationAndLifecycle() {
        long archive=availableArchive();
        Long current=jdbc.queryForObject("SELECT current_version_id FROM archive WHERE id=?",Long.class,archive);
        jdbc.update("INSERT INTO archive_file(storage_key,sha256,size_bytes,media_type) VALUES(?,?,1,'text/plain')",java.util.UUID.randomUUID().toString(),"c".repeat(64));
        long file=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        jdbc.update("INSERT INTO archive_version(archive_id,version_number,original_filename,file_id,status,uploaded_by) VALUES(?,2,'historic.txt',?,'SUPERSEDED',103)",archive,file);
        long historic=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        jdbc.update("INSERT INTO loan_request(user_id,archive_id,version_id,reason,status) VALUES(101,?,?,'access','ACTIVE')",archive,current);
        long loan=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class); Instant now=Instant.now();
        jdbc.update("INSERT INTO archive_grant(loan_id,user_id,archive_id,version_id,starts_at,expires_at) VALUES(?,101,?,?,?,?)",loan,archive,current,java.sql.Timestamp.from(now.minusSeconds(10)),java.sql.Timestamp.from(now.plusSeconds(60)));
        org.assertj.core.api.Assertions.assertThat(access.canRead(105,archive,current,now).allowed()).isFalse();
        org.assertj.core.api.Assertions.assertThat(access.canRead(101,archive,current,now).allowed()).isTrue();
        org.assertj.core.api.Assertions.assertThat(access.canRead(101,archive,historic,now).allowed()).isFalse();
        org.assertj.core.api.Assertions.assertThat(access.canRead(101,archive,current,now.plusSeconds(61)).allowed()).isFalse();
        jdbc.update("UPDATE archive_grant SET revoked_at=CURRENT_TIMESTAMP(6),revoked_by=103 WHERE loan_id=?",loan);
        org.assertj.core.api.Assertions.assertThat(access.canRead(101,archive,current,now).reason()).isEqualTo("NO_ACTIVE_GRANT");
        jdbc.update("UPDATE archive SET status='MAINTENANCE' WHERE id=?",archive);
        org.assertj.core.api.Assertions.assertThat(access.canRead(101,archive,current,now).reason()).isEqualTo("ARCHIVE_UNAVAILABLE");
    }
    @Test void departmentAndConcurrentLeaderDecisionsAreEnforced() throws Exception {
        long archive=availableArchive(),loan=request("demo.employee",Long.toString(archive));
        jdbc.update("INSERT INTO sys_department(id,name) VALUES(200,'Other department')");
        jdbc.update("UPDATE sys_user SET department_id=200 WHERE id=101");
        try {
            mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+login("demo.leader")).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"))
                .andExpect(status().isForbidden());
        } finally { jdbc.update("UPDATE sys_user SET department_id=100 WHERE id=101"); }
        var leader=new cn.edu.archive.auth.model.CurrentUser(102,"demo.leader",100L,java.util.List.of("DEPARTMENT_LEADER"));
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(()->decisionResult(loan,leader));
            var second=pool.submit(()->decisionResult(loan,leader));
            java.util.List<String> results=java.util.List.of(first.get(),second.get());
            org.assertj.core.api.Assertions.assertThat(results).containsExactlyInAnyOrder("OK","CONFLICT");
            org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM loan_approval WHERE loan_id=? AND stage='LEADER'",Integer.class,loan)).isEqualTo(1);
        } finally { pool.shutdownNow(); }
    }
    private String decisionResult(long loan,cn.edu.archive.auth.model.CurrentUser leader) {
        try { loans.leaderDecision(loan,true,"parallel",leader); return "OK"; }
        catch(org.springframework.web.server.ResponseStatusException exception) { return exception.getStatusCode().value()==409 ? "CONFLICT":"HTTP_"+exception.getStatusCode().value(); }
    }
    @Test void archiveAdminCanRevokeAnActiveGrant() throws Exception {
        long archive=availableArchive(),loan=request("demo.employee",Long.toString(archive));
        String leader=login("demo.leader"),admin=login("demo.archive");
        mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+leader).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"));
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":\""+Instant.now().minusSeconds(1)+"\",\"expiresAt\":\""+Instant.now().plusSeconds(600)+"\"}"));
        mvc.perform(post("/api/v1/loans/"+loan+"/revoke").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"withdrawn\"}"))
            .andExpect(status().isOk());
        mvc.perform(post("/api/v1/loans/"+loan+"/revoke").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"again\"}"))
            .andExpect(status().isConflict());
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("SELECT revoked_at IS NOT NULL FROM archive_grant WHERE loan_id=?",Boolean.class,loan)).isTrue();
    }
    @Test void requestRolesVersionsGrantRangesAndInboxStagesAreValidated() throws Exception {
        long archive=availableArchive(); String employee=login("demo.employee"),leader=login("demo.leader"),admin=login("demo.archive");
        mvc.perform(post("/api/v1/loans").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content("{\"archiveId\":"+archive+",\"reason\":\"request\"}"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/loans").header("Authorization","Bearer "+employee).contentType(MediaType.APPLICATION_JSON).content("{\"archiveId\":999999,\"reason\":\"request\"}"))
            .andExpect(status().isNotFound());
        long other=availableArchive(); Long otherVersion=jdbc.queryForObject("SELECT current_version_id FROM archive WHERE id=?",Long.class,other);
        mvc.perform(post("/api/v1/loans").header("Authorization","Bearer "+employee).contentType(MediaType.APPLICATION_JSON).content("{\"archiveId\":"+archive+",\"versionId\":"+otherVersion+",\"reason\":\"request\"}"))
            .andExpect(status().isConflict());
        long versionless=availableArchive();jdbc.update("UPDATE archive SET current_version_id=NULL WHERE id=?",versionless);
        mvc.perform(post("/api/v1/loans").header("Authorization","Bearer "+employee).contentType(MediaType.APPLICATION_JSON).content("{\"archiveId\":"+versionless+",\"reason\":\"request\"}"))
            .andExpect(status().isConflict());
        long loan=request("demo.employee",Long.toString(archive));
        Long current=jdbc.queryForObject("SELECT current_version_id FROM archive WHERE id=?",Long.class,archive);
        mvc.perform(post("/api/v1/loans").header("Authorization","Bearer "+employee).contentType(MediaType.APPLICATION_JSON).content("{\"archiveId\":"+archive+",\"versionId\":"+current+",\"reason\":\"version selected\"}"))
            .andExpect(status().isOk());
        mvc.perform(post("/api/v1/loans/999999/renewal").header("Authorization","Bearer "+employee).contentType(MediaType.APPLICATION_JSON).content("{\"archiveId\":"+archive+",\"reason\":\"renew\"}"))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/loans/inbox").header("Authorization","Bearer "+leader).param("stage","LEADER")).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        mvc.perform(get("/api/v1/loans/inbox").header("Authorization","Bearer "+admin).param("stage","ADMIN")).andExpect(status().isOk()).andExpect(jsonPath("$.data").isArray());
        mvc.perform(post("/api/v1/loans/"+loan+"/return").header("Authorization","Bearer "+leader)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+leader).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"));
        String expired=Instant.now().minusSeconds(60).toString();
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":\""+expired+"\",\"expiresAt\":\""+expired+"\"}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":\""+Instant.now()+"\",\"expiresAt\":\""+Instant.now().plusSeconds(600)+"\"}"))
            .andExpect(status().isOk());
    }
    @Test void systemAdminAndMalformedGrantRangesFollowAdminRules() throws Exception {
        long archive=availableArchive(),loan=request("demo.employee",Long.toString(archive));
        String leader=login("demo.leader"),system=login("demo.system");
        mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+leader).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"));
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+system).contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":null,\"expiresAt\":\""+Instant.now().plusSeconds(300)+"\"}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+system).contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":\""+Instant.now()+"\",\"expiresAt\":null}"))
            .andExpect(status().isBadRequest());
        Instant start=Instant.now().plusSeconds(60);
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+system).contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":\""+start+"\",\"expiresAt\":\""+start.plusSeconds(300)+"\"}"))
            .andExpect(status().isOk());
    }
    @Test void concurrentRenewalsForOneParentCreateOnlyOneChild() throws Exception {
        long archive=availableArchive(),loan=request("demo.employee",Long.toString(archive));
        String leader=login("demo.leader"),admin=login("demo.archive"),employee=login("demo.employee");
        mvc.perform(post("/api/v1/loans/"+loan+"/leader-decision").header("Authorization","Bearer "+leader).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"));
        mvc.perform(post("/api/v1/loans/"+loan+"/grant").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"startsAt\":\""+Instant.now().minusSeconds(1)+"\",\"expiresAt\":\""+Instant.now().plusSeconds(900)+"\"}"));
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(()->renewalStatus(loan,archive,employee));
            var second=pool.submit(()->renewalStatus(loan,archive,employee));
            org.assertj.core.api.Assertions.assertThat(java.util.List.of(first.get(),second.get()))
                .containsExactlyInAnyOrder(200,409);
        } finally { pool.shutdownNow(); }
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM loan_request WHERE renewal_of=?",Integer.class,loan)).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM archive_grant WHERE loan_id IN (SELECT id FROM loan_request WHERE renewal_of=?)",Integer.class,loan)).isZero();
        long child=jdbc.queryForObject("SELECT id FROM loan_request WHERE renewal_of=?",Long.class,loan);
        mvc.perform(post("/api/v1/loans/"+child+"/leader-decision").header("Authorization","Bearer "+leader).contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"))
            .andExpect(status().isOk());
        mvc.perform(post("/api/v1/loans/"+child+"/grant").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"startsAt\":\""+Instant.now().minusSeconds(1)+"\",\"expiresAt\":\""+Instant.now().plusSeconds(900)+"\"}"))
            .andExpect(status().isOk());
        mvc.perform(post("/api/v1/loans/"+loan+"/renewal").header("Authorization","Bearer "+employee).contentType(MediaType.APPLICATION_JSON)
                .content("{\"archiveId\":"+archive+",\"reason\":\"again\"}"))
            .andExpect(status().isConflict());
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM loan_request WHERE renewal_of=?",Integer.class,loan)).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM archive_grant WHERE loan_id IN (SELECT id FROM loan_request WHERE renewal_of=?)",Integer.class,loan)).isEqualTo(1);
        mvc.perform(get("/api/v1/loans/inbox").header("Authorization","Bearer "+leader).param("stage","OTHER"))
            .andExpect(status().isBadRequest());
    }
    private int renewalStatus(long parent,long archive,String employee) {
        try {
            return mvc.perform(post("/api/v1/loans/"+parent+"/renewal").header("Authorization","Bearer "+employee)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"archiveId\":"+archive+",\"reason\":\"renew\"}"))
                .andReturn().getResponse().getStatus();
        } catch(Exception exception) { throw new IllegalStateException(exception); }
    }
    @Test void accessRejectsMissingUsersVersionsAndCurrentVersionlessArchives() {
        long archive=availableArchive(); Long current=jdbc.queryForObject("SELECT current_version_id FROM archive WHERE id=?",Long.class,archive);
        org.assertj.core.api.Assertions.assertThat(access.canRead(999999,archive,current,Instant.now()).reason()).isEqualTo("USER_DISABLED_OR_MISSING");
        org.assertj.core.api.Assertions.assertThat(access.canRead(101,archive,999999L,Instant.now()).reason()).isEqualTo("VERSION_UNAVAILABLE");
        jdbc.update("UPDATE archive SET current_version_id=NULL WHERE id=?",archive);
        org.assertj.core.api.Assertions.assertThat(access.canRead(101,archive,null,Instant.now()).reason()).isEqualTo("VERSION_MISSING");
    }
}
