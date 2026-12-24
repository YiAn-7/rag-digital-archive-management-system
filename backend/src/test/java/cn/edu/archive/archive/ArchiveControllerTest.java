package cn.edu.archive.archive;

import cn.edu.archive.archive.api.ArchiveController;
import cn.edu.archive.archive.model.ArchiveStatus;
import cn.edu.archive.archive.model.ArchivePage;
import cn.edu.archive.archive.service.ArchiveService;
import cn.edu.archive.auth.model.CurrentUser;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ArchiveControllerTest {
    @Test void routesMetadataAndVersionActionsUsingAuthenticatedPrincipal() {
        var service=mock(ArchiveService.class); var controller=new ArchiveController(service);
        var user=new CurrentUser(9,"archivist",null,List.of("ARCHIVE_ADMIN"));
        var auth=UsernamePasswordAuthenticationToken.authenticated(user,"",List.of());
        when(service.list("minutes",1,10)).thenReturn(new ArchivePage<>(List.of(Map.of("id",1L)),1,1,10));
        assertEquals(1,controller.list("minutes",1,10).records().size());
        when(service.detail(1)).thenReturn(Map.of("id",1L)); assertEquals(1L,controller.detail(1).get("id"));
        var metadata=new ArchiveController.Metadata("Minutes","Short note","Records");
        when(service.create("Minutes","Short note","Records",user)).thenReturn(1L);
        assertEquals(1L,controller.create(metadata,auth).get("id"));
        controller.update(1,metadata,2,auth);
        var file=new MockMultipartFile("file","note.txt","text/plain","body".getBytes());
        controller.upload(1,file,auth); controller.submit(1,auth); controller.approve(1,23,auth);
        controller.status(1,new ArchiveController.StatusBody(ArchiveStatus.ARCHIVED),auth);
        verify(service).update(1,"Minutes","Short note","Records",2,user);
        verify(service).changeStatus(1,ArchiveStatus.ARCHIVED,user);
        verify(service).approve(1,23,user);
    }
}
