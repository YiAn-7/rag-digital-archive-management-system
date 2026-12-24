package cn.edu.archive.archive;

import cn.edu.archive.archive.service.ArchiveFileStorage;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class ArchiveFileStorageTest {
    @TempDir Path temp;
    @Test void storesAllowedFileWithServerKeyAndDigest() throws Exception {
        var storage=new ArchiveFileStorage(temp.toString(),32);
        var staged=storage.prepare(new MockMultipartFile("file","minutes.txt","text/plain","hello".getBytes()));
        storage.finalizeFile(staged);
        var result=staged;
        assertEquals(64,result.sha256().length()); assertEquals(5,result.sizeBytes());
        assertTrue(Files.exists(result.targetPath()));
    }
    @Test void rejectsBadExtensionEmptyOversizeAndTraversal() {
        var storage=new ArchiveFileStorage(temp.toString(),3);
        assertThrows(ResponseStatusException.class,()->storage.prepare(new MockMultipartFile("file","x.exe","application/octet-stream",new byte[]{1})));
        assertThrows(ResponseStatusException.class,()->storage.prepare(new MockMultipartFile("file","x.txt","text/plain",new byte[]{})));
        assertThrows(ResponseStatusException.class,()->storage.prepare(new MockMultipartFile("file","x.txt","text/plain",new byte[]{1,2,3,4})));
        assertThrows(ResponseStatusException.class,()->storage.prepare(new MockMultipartFile("file","../x.txt","text/plain",new byte[]{1})));
    }
    @Test void acceptsDocumentExtensionsAndRejectsUnsafeNameVariants() {
        var storage=new ArchiveFileStorage(temp.toString(),32);
        var docx=storage.prepare(new MockMultipartFile("file","draft.docx","application/octet-stream",new byte[]{1}));
        storage.finalizeFile(docx);
        var pdf=storage.prepare(new MockMultipartFile("file","draft.pdf","application/octet-stream",new byte[]{2}));
        storage.finalizeFile(pdf);
        assertEquals("application/pdf",pdf.mediaType());
        assertThrows(ResponseStatusException.class,()->storage.prepare(new MockMultipartFile("file","folder\\x.txt","text/plain",new byte[]{1})));
        assertThrows(ResponseStatusException.class,()->storage.prepare(new MockMultipartFile("file","folder/x.txt","text/plain",new byte[]{1})));
        assertThrows(ResponseStatusException.class,()->storage.prepare(new MockMultipartFile("file","   ","text/plain",new byte[]{1})));
    }
    @Test void rejectsStreamThatExceedsDeclaredSizeAndIoFailure() throws Exception {
        var storage=new ArchiveFileStorage(temp.toString(),3);
        var lying=new MockMultipartFile("file","x.txt","text/plain",new byte[]{1}) {
            @Override public long getSize(){return 1;}
            @Override public java.io.InputStream getInputStream(){return new java.io.ByteArrayInputStream(new byte[]{1,2,3,4});}
        };
        assertThrows(ResponseStatusException.class,()->storage.prepare(lying));
        var broken=new MockMultipartFile("file","x.txt","text/plain",new byte[]{1}) {
            @Override public java.io.InputStream getInputStream() throws java.io.IOException { throw new java.io.IOException("test failure"); }
        };
        assertThrows(ResponseStatusException.class,()->storage.prepare(broken));
    }
}
