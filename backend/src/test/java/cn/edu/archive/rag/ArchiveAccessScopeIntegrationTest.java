package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;

import cn.edu.archive.auth.AuthControllerTest;
import cn.edu.archive.loan.service.ArchiveAccessService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

class ArchiveAccessScopeIntegrationTest extends AuthControllerTest {
    private static final String SCHEMA = newSchema();

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry properties) throws Exception { database(properties, SCHEMA); }

    @AfterAll
    static void cleanupSchema() throws Exception { cleanup(SCHEMA); }

    @Autowired private ArchiveAccessService access;

    @Test
    void returnsOnlyActiveAvailableCurrentOrExplicitlyAuthorizedHistoricalVersions() {
        Instant now = Instant.now();
        assertThat(access.authorizedVersions(0, null, now)).isEmpty();
        assertThat(access.authorizedVersions(101, null, null)).isEmpty();
        assertThat(access.authorizedVersions(101, 0L, now)).isEmpty();
        long current = archive("Current grant", "AVAILABLE", new String[] {"SUPERSEDED", "AVAILABLE"}, 2,
                null, now.minusSeconds(30), now.plusSeconds(300), null);
        long expired = archive("Expired grant", "AVAILABLE", new String[] {"AVAILABLE"}, 1,
                null, now.minusSeconds(300), now.minusSeconds(1), null);
        long revoked = archive("Revoked grant", "AVAILABLE", new String[] {"AVAILABLE"}, 1,
                null, now.minusSeconds(30), now.plusSeconds(300), now.minusSeconds(1));
        long archived = archive("Archived file", "ARCHIVED", new String[] {"AVAILABLE"}, 1,
                null, now.minusSeconds(30), now.plusSeconds(300), null);
        long history = archive("Version grant", "AVAILABLE", new String[] {"SUPERSEDED", "AVAILABLE"}, 2,
                1, now.minusSeconds(30), now.plusSeconds(300), null);

        var currentScopes = access.authorizedVersions(101, null, now);
        assertThat(currentScopes).extracting(ArchiveAccessService.AuthorizedVersion::archiveId)
                .containsExactly(current);
        assertThat(currentScopes).filteredOn(item -> item.archiveId() == current).singleElement()
                .extracting(ArchiveAccessService.AuthorizedVersion::versionId).isEqualTo(latestVersion(current));
        assertThat(access.authorizedVersions(101, version(history, 1), now))
                .containsExactly(new ArchiveAccessService.AuthorizedVersion(history, version(history, 1), "Version grant", "v1"));
        assertThat(access.authorizedVersions(105, null, now)).isEmpty();
        assertThat(currentScopes).noneMatch(item -> item.archiveId() == expired || item.archiveId() == revoked
                || item.archiveId() == archived || item.archiveId() == history);
    }

    private long archive(String title, String status, String[] versionStatuses, int currentVersionNumber,
            Integer grantVersionNumber, Instant starts, Instant expires, Instant revoked) {
        jdbc.update("INSERT INTO archive(title,status,created_by) VALUES(?,?,103)", title, status);
        long archiveId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        long currentVersionId = 0;
        long grantedVersionId = 0;
        for (int index = 0; index < versionStatuses.length; index++) {
            int versionNumber = index + 1;
            String storageKey = UUID.randomUUID().toString();
            jdbc.update("INSERT INTO archive_file(storage_key,sha256,size_bytes,media_type) VALUES(?,?,?,?)", storageKey,
                    "a".repeat(64), 1, "text/plain");
            long fileId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            jdbc.update("INSERT INTO archive_version(archive_id,version_number,original_filename,file_id,status,uploaded_by) VALUES(?,?,?,?,?,103)",
                    archiveId, versionNumber, "fixture.txt", fileId, versionStatuses[index]);
            long versionId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            if (versionNumber == currentVersionNumber) currentVersionId = versionId;
            if (grantVersionNumber != null && versionNumber == grantVersionNumber) grantedVersionId = versionId;
        }
        jdbc.update("UPDATE archive SET current_version_id=? WHERE id=?", currentVersionId, archiveId);
        long grantVersionId = grantVersionNumber == null ? 0 : grantedVersionId;
        jdbc.update("INSERT INTO loan_request(user_id,archive_id,version_id,reason,status) VALUES(101,?,?,?,'ACTIVE')",
                archiveId, grantVersionNumber == null ? null : grantVersionId, "fixture grant");
        long loanId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO archive_grant(loan_id,user_id,archive_id,version_id,starts_at,expires_at,revoked_at,revoked_by) VALUES(?,101,?,?,?,?,?,?)",
                loanId, archiveId, grantVersionNumber == null ? null : grantVersionId,
                java.sql.Timestamp.from(starts), java.sql.Timestamp.from(expires),
                revoked == null ? null : java.sql.Timestamp.from(revoked), revoked == null ? null : 103);
        return archiveId;
    }

    private long latestVersion(long archiveId) {
        return jdbc.queryForObject("SELECT current_version_id FROM archive WHERE id=?", Long.class, archiveId);
    }
    private long version(long archiveId, int number) {
        return jdbc.queryForObject("SELECT id FROM archive_version WHERE archive_id=? AND version_number=?", Long.class, archiveId, number);
    }
}
