package cn.edu.archive.archive;

import cn.edu.archive.archive.api.ArchiveController;
import cn.edu.archive.archive.model.ArchiveStatus;
import cn.edu.archive.archive.model.ArchivePage;
import cn.edu.archive.archive.service.ArchiveService;
import cn.edu.archive.audit.AuditService;
import cn.edu.archive.config.RedisCacheConfig;
import cn.edu.archive.auth.model.CurrentUser;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ArchiveControllerTest {
    @Test void routesMetadataAndVersionActionsUsingAuthenticatedPrincipal() {
        var service=mock(ArchiveService.class); var audit=mock(AuditService.class);var cache=mock(RedisCacheConfig.class);var controller=new ArchiveController(service,audit,cache);var request=new MockHttpServletRequest();request.setAttribute("traceId","controller-test");
        var user=new CurrentUser(9,"archivist",null,List.of("ARCHIVE_ADMIN"));
        var auth=UsernamePasswordAuthenticationToken.authenticated(user,"",List.of());
        when(cache.list("minutes",1,10)).thenReturn(new ArchivePage<>(List.of(Map.of("id",1L)),1,1,10));
        assertEquals(1,controller.list("minutes",1,10).records().size());
        when(service.detail(1)).thenReturn(Map.of("id",1L)); assertEquals(1L,controller.detail(1).get("id"));
        var metadata=new ArchiveController.Metadata("Minutes","Short note","Records");
        when(service.create("Minutes","Short note","Records",user)).thenReturn(1L);
        assertEquals(1L,controller.create(metadata,auth,request).get("id"));
        controller.update(1,metadata,2,auth,request);
        var file=new MockMultipartFile("file","note.txt","text/plain","body".getBytes());
        when(service.upload(anyLong(),any(),any())).thenReturn(new cn.edu.archive.archive.model.ArchiveVersion(23,1,"note.txt","DRAFT",java.time.LocalDateTime.now()));
        controller.upload(1,file,auth,request); controller.submit(1,auth,request); controller.approve(1,23,auth,request);
        controller.status(1,new ArchiveController.StatusBody(ArchiveStatus.ARCHIVED),auth,request);
        verify(service).update(1,"Minutes","Short note","Records",2,user);
        verify(service).changeStatus(1,ArchiveStatus.ARCHIVED,user);
        verify(service).approve(1,23,user);
    }
}
