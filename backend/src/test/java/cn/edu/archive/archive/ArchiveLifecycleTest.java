package cn.edu.archive.archive;

import cn.edu.archive.archive.service.ArchiveFileStorage;
import cn.edu.archive.archive.service.ArchiveService;
import cn.edu.archive.auth.model.CurrentUser;
import java.util.List;
import java.util.Map;
import cn.edu.archive.archive.model.ArchivePage;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.sql.ResultSet;
import java.nio.file.Path;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ArchiveLifecycleTest {
    @Test void preventsNonAdminArchiveCreation() {
        var service=new ArchiveService(mock(JdbcTemplate.class),mock(ArchiveFileStorage.class));
        assertThrows(AccessDeniedException.class,()->service.create("title",null,null,new CurrentUser(2,"person",null,List.of("EMPLOYEE"))));
    }
    @Test void reportsMissingArchiveAndRejectsReviewWithoutPendingVersion() {
        var jdbc=mock(JdbcTemplate.class); var service=new ArchiveService(jdbc,mock(ArchiveFileStorage.class));
        var admin=new CurrentUser(1,"admin",null,List.of("ARCHIVE_ADMIN"));
        when(jdbc.queryForList(anyString(),eq(99L))).thenReturn(List.of());
        assertThrows(ResponseStatusException.class,()->service.submit(99,admin));
        when(jdbc.queryForList(anyString(),eq(1L))).thenReturn(List.of(java.util.Map.of("id",1L,"status","DRAFT")));
        when(jdbc.queryForObject(anyString(),eq(Integer.class),eq(1L))).thenReturn(0);
        assertThrows(ResponseStatusException.class,()->service.submit(1,admin));
    }
    @Test void refusesSubmissionWhenMultipleDraftsOrReviewAlreadyExists() {
        var jdbc=mock(JdbcTemplate.class);var service=new ArchiveService(jdbc,mock(ArchiveFileStorage.class));
        var admin=new CurrentUser(1,"admin",null,List.of("ARCHIVE_ADMIN"));
        when(jdbc.queryForList(anyString(),eq(1L))).thenReturn(List.of(Map.of("id",1L,"status","DRAFT")));
        when(jdbc.queryForObject(contains("status='DRAFT'"),eq(Integer.class),eq(1L))).thenReturn(2);
        assertThrows(ResponseStatusException.class,()->service.submit(1,admin));
        when(jdbc.queryForObject(contains("status='DRAFT'"),eq(Integer.class),eq(1L))).thenReturn(1);
        when(jdbc.queryForObject(contains("status='PENDING_REVIEW'"),eq(Integer.class),eq(1L))).thenReturn(1);
        assertThrows(ResponseStatusException.class,()->service.submit(1,admin));
    }
    @Test void refusesSecondUnreviewedVersionUpload() {
        var jdbc=mock(JdbcTemplate.class);var storage=mock(ArchiveFileStorage.class);var service=new ArchiveService(jdbc,storage);
        when(jdbc.queryForList(anyString(),eq(7L))).thenReturn(List.of(Map.of("id",7L,"status","AVAILABLE")));
        when(jdbc.queryForObject(contains("status IN"),eq(Integer.class),eq(7L))).thenReturn(1);
        assertThrows(ResponseStatusException.class,()->service.upload(7,mock(org.springframework.web.multipart.MultipartFile.class),new CurrentUser(1,"admin",null,List.of("ARCHIVE_ADMIN"))));
        verifyNoInteractions(storage);
    }
    @Test void createsUpdatesSearchesAndLoadsMetadata() {
        var jdbc=mock(JdbcTemplate.class); var service=new ArchiveService(jdbc,mock(ArchiveFileStorage.class));
        var admin=new CurrentUser(7,"admin",null,List.of("SYSTEM_ADMIN"));
        when(jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class)).thenReturn(14L);
        assertEquals(14,service.create("Title","Summary","General",admin));
        when(jdbc.queryForList(anyString(),eq(14L))).thenReturn(List.of(Map.of("id",14L,"status","DRAFT")));
        when(jdbc.update(anyString(),eq("Changed"),eq("Summary"),eq("General"),eq(14L),eq(0L))).thenReturn(1);
        service.update(14,"Changed","Summary","General",0,admin);
        when(jdbc.queryForObject(contains("COUNT(*)"),eq(Long.class),eq("%title%"))).thenReturn(2L);
        when(jdbc.queryForList(anyString(),eq("%title%"),eq(10),eq(20L))).thenReturn(List.of(Map.of("id",14L),Map.of("id",15L)));
        var page=service.list("title",2,10);
        assertEquals(new ArchivePage<>(List.of(Map.of("id",14L),Map.of("id",15L)),2L,2,10),page);
        when(jdbc.queryForObject(contains("COUNT(*)"),eq(Long.class),eq("%%"))).thenReturn(0L);
        when(jdbc.queryForList(anyString(),eq("%%"),eq(20),eq(0L))).thenReturn(List.of());
        assertEquals(new ArchivePage<>(List.of(),0L,0,20),service.list(null,0,20));
        assertThrows(ResponseStatusException.class,()->service.list(null,-1,20));
        assertThrows(ResponseStatusException.class,()->service.list(null,0,101));
        when(jdbc.queryForList(anyString(),eq(14L))).thenReturn(List.of(new java.util.HashMap<>(Map.of("id",14L,"title","Changed","description","Summary","category","General","status","DRAFT","rowVersion",1L))));
        when(jdbc.query(anyString(),any(RowMapper.class),eq(14L))).thenReturn(List.of());
        assertEquals(List.of(),service.detail(14).get("versions"));
    }
    @Test void checksOptimisticUpdateAndStatusTransitions() {
        var jdbc=mock(JdbcTemplate.class); var service=new ArchiveService(jdbc,mock(ArchiveFileStorage.class));
        var admin=new CurrentUser(1,"admin",null,List.of("ARCHIVE_ADMIN"));
        when(jdbc.queryForList(anyString(),eq(3L))).thenReturn(List.of(Map.of("id",3L,"status","DRAFT")));
        when(jdbc.update(anyString(),eq("x"),isNull(),isNull(),eq(3L),eq(2L))).thenReturn(0);
        assertThrows(ResponseStatusException.class,()->service.update(3,"x",null,null,2,admin));
        when(jdbc.queryForList(anyString(),eq(3L))).thenReturn(List.of(Map.of("id",3L,"status","AVAILABLE")));
        assertThrows(ResponseStatusException.class,()->service.update(3,"x",null,null,2,admin));
        when(jdbc.queryForList(anyString(),eq(3L))).thenReturn(List.of(Map.of("id",3L,"status","AVAILABLE")));
        service.changeStatus(3,cn.edu.archive.archive.model.ArchiveStatus.MAINTENANCE,admin);
        service.changeStatus(3,cn.edu.archive.archive.model.ArchiveStatus.ARCHIVED,admin);
        when(jdbc.queryForList(anyString(),eq(3L))).thenReturn(List.of(Map.of("id",3L,"status","MAINTENANCE")));
        service.changeStatus(3,cn.edu.archive.archive.model.ArchiveStatus.AVAILABLE,admin);
        service.changeStatus(3,cn.edu.archive.archive.model.ArchiveStatus.ARCHIVED,admin);
        assertThrows(ResponseStatusException.class,()->service.changeStatus(3,cn.edu.archive.archive.model.ArchiveStatus.DRAFT,admin));
    }
    @Test void uploadsSubmitsAndApprovesVersionsWhileKeepingTransactionalFileCleanup() throws Exception {
        var jdbc=mock(JdbcTemplate.class); var storage=mock(ArchiveFileStorage.class); var service=new ArchiveService(jdbc,storage);
        var admin=new CurrentUser(1,"admin",null,List.of("ARCHIVE_ADMIN"));
        when(jdbc.queryForList(anyString(),eq(5L))).thenReturn(List.of(Map.of("id",5L,"status","DRAFT")));
        var staged=new ArchiveFileStorage.StagedFile("key",Path.of("temp"),Path.of("target"),"sha",4,"text/plain");
        when(storage.prepare(any())).thenReturn(staged);
        when(jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class)).thenReturn(20L,21L);
        when(jdbc.queryForObject(contains("status IN"),eq(Integer.class),eq(5L))).thenReturn(0);
        when(jdbc.queryForObject(contains("MAX(version_number)"),eq(Integer.class),eq(5L))).thenReturn(1);
        when(jdbc.queryForObject(anyString(),any(RowMapper.class),eq(21L))).thenReturn(new cn.edu.archive.archive.model.ArchiveVersion(21,1,"x.txt","DRAFT",java.time.LocalDateTime.now()));
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertEquals("x.txt",service.upload(5,new org.springframework.mock.web.MockMultipartFile("file","x.txt","text/plain","data".getBytes()),admin).filename());
            TransactionSynchronizationManager.getSynchronizations().forEach(sync->sync.afterCompletion(org.springframework.transaction.support.TransactionSynchronization.STATUS_COMMITTED));
        } finally { TransactionSynchronizationManager.clearSynchronization(); }
        verify(storage).finalizeFile(staged); verify(storage,never()).discard(staged);
        when(jdbc.queryForObject(contains("status='DRAFT'"),eq(Integer.class),eq(5L))).thenReturn(1);
        when(jdbc.queryForObject(contains("status='PENDING_REVIEW'"),eq(Integer.class),eq(5L))).thenReturn(0);
        service.submit(5,admin);
        var rs=mock(ResultSet.class); when(rs.next()).thenReturn(true); when(rs.getLong(1)).thenReturn(21L);
        when(jdbc.query(anyString(),any(ResultSetExtractor.class),eq(5L),eq(21L))).thenAnswer(call -> ((ResultSetExtractor<?>)call.getArgument(1)).extractData(rs));
        service.approve(5,21,admin);
        verify(jdbc).update(contains("status='REJECTED'"),eq(1L),eq(5L),eq(21L));
        when(jdbc.query(anyString(),any(ResultSetExtractor.class),eq(6L),eq(99L))).thenReturn(null);
        assertThrows(ResponseStatusException.class,()->service.approve(6,99,admin));
        assertThrows(ResponseStatusException.class,()->service.submit(6,admin));
    }
    @Test void permitsReplacementFromAvailableAndMaintenanceAndCleansRolledBackFiles() {
        for(String status:List.of("AVAILABLE","MAINTENANCE")) {
            var jdbc=mock(JdbcTemplate.class); var storage=mock(ArchiveFileStorage.class); var service=new ArchiveService(jdbc,storage);
            var admin=new CurrentUser(1,"admin",null,List.of("ARCHIVE_ADMIN"));
            when(jdbc.queryForList(anyString(),eq(5L))).thenReturn(List.of(Map.of("id",5L,"status",status)));
            var staged=new ArchiveFileStorage.StagedFile("key"+status,Path.of("temp"),Path.of("target"),"sha",1,"text/plain");
            when(storage.prepare(any())).thenReturn(staged);
            when(jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class)).thenReturn(30L,31L);
            when(jdbc.queryForObject(contains("status IN"),eq(Integer.class),eq(5L))).thenReturn(0);
            when(jdbc.queryForObject(contains("MAX(version_number)"),eq(Integer.class),eq(5L))).thenReturn(1);
            when(jdbc.queryForObject(anyString(),any(RowMapper.class),eq(31L))).thenReturn(new cn.edu.archive.archive.model.ArchiveVersion(31,2,"file","DRAFT",java.time.LocalDateTime.now()));
            TransactionSynchronizationManager.initSynchronization();
            try {
                var file=mock(org.springframework.web.multipart.MultipartFile.class); when(file.getOriginalFilename()).thenReturn(null);
                service.upload(5,file,admin);
                TransactionSynchronizationManager.getSynchronizations().forEach(sync->sync.afterCompletion(org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK));
            } finally { TransactionSynchronizationManager.clearSynchronization(); }
            verify(storage).discard(staged); verify(storage).finalizeFile(staged);
        }
        var jdbc=mock(JdbcTemplate.class); var storage=mock(ArchiveFileStorage.class); var service=new ArchiveService(jdbc,storage);
        when(jdbc.queryForList(anyString(),eq(8L))).thenReturn(List.of(Map.of("id",8L,"status","ARCHIVED")));
        assertThrows(ResponseStatusException.class,()->service.upload(8,mock(org.springframework.web.multipart.MultipartFile.class),new CurrentUser(1,"admin",null,List.of("ARCHIVE_ADMIN"))));
    }
}
