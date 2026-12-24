package cn.edu.archive.archive;

import cn.edu.archive.archive.service.ArchiveFileStorage;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import java.io.ByteArrayOutputStream;

class ArchiveFileStorageTest {
    private Path temp;
    @BeforeEach void createTestRoot() throws Exception { temp=Files.createTempDirectory(Path.of("D:/"),"archive-file-test-"); }
    @AfterEach void removeTestRoot() throws Exception {
        if(Files.exists(temp)) try(var paths=Files.walk(temp)) {
            for(Path path:paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }
    @Test void storesAllowedFileWithServerKeyAndDigest() throws Exception {
        var storage=new ArchiveFileStorage(temp.toString(),32_000);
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
    @Test void acceptsDocumentExtensionsAndRejectsUnsafeNameVariants() throws Exception {
        var storage=new ArchiveFileStorage(temp.toString(),32_000);
        var docx=storage.prepare(new MockMultipartFile("file","draft.docx","application/octet-stream",new byte[]{1}));
        storage.finalizeFile(docx);
        var pdf=storage.prepare(new MockMultipartFile("file","draft.pdf","application/pdf",pdf("searchable text")));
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
        try(var files=Files.walk(temp)){assertEquals(0,files.filter(Files::isRegularFile).count());}
    }
    @Test void acceptsOnlyValidPdfWithExtractableText() throws Exception {
        var storage=new ArchiveFileStorage(temp.toString(),32_000);
        var textPdf=pdf("A searchable archive record");
        var stored=storage.prepare(new MockMultipartFile("file","record.pdf","application/pdf",textPdf));
        storage.discard(stored);
        var imageOnlyPdf=pdf(null);
        assertThrows(ResponseStatusException.class,()->storage.prepare(new MockMultipartFile("file","scan.pdf","application/pdf",imageOnlyPdf)));
        assertThrows(ResponseStatusException.class,()->storage.prepare(new MockMultipartFile("file","broken.pdf","application/pdf","not a pdf".getBytes())));
    }
    @Test void rejectsSymlinkedStorageRoot() throws Exception {
        Path actual=Files.createDirectory(temp.resolve("actual"));
        Path link=temp.resolve("linked-root");
        if(System.getProperty("os.name","").toLowerCase(java.util.Locale.ROOT).contains("windows")) {
            var process=new ProcessBuilder("cmd.exe","/c","mklink /J \""+link+"\" \""+actual+"\"").redirectErrorStream(true).start();
            try(var output=process.getInputStream()){output.transferTo(java.io.OutputStream.nullOutputStream());}
            assertEquals(0,process.waitFor());
            int attributes=com.sun.jna.platform.win32.Kernel32.INSTANCE.GetFileAttributes(link.toString());
            assertNotEquals(-1,attributes);assertTrue((attributes&0x400)!=0);
        } else Files.createSymbolicLink(link,actual);
        var storage=new ArchiveFileStorage(link.toString(),32);
        assertThrows(ResponseStatusException.class,()->storage.prepare(new MockMultipartFile("file","record.txt","text/plain",new byte[]{1})));
    }
    private byte[] pdf(String text) throws Exception {
        try(PDDocument document=new PDDocument();ByteArrayOutputStream output=new ByteArrayOutputStream()) {
            var page=new PDPage();document.addPage(page);
            if(text!=null) try(PDPageContentStream content=new PDPageContentStream(document,page)) {
                content.beginText();content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),12);content.newLineAtOffset(40,700);content.showText(text);content.endText();
            }
            document.save(output);return output.toByteArray();
        }
    }
}
