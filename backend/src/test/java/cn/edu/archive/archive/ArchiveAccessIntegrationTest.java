package cn.edu.archive.archive;

import cn.edu.archive.auth.AuthControllerTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ArchiveAccessIntegrationTest extends AuthControllerTest {
    private static final String SCHEMA=newSchema();
    private static final Path FILE_ROOT=Path.of("D:/archive-rag-api-test-"+UUID.randomUUID());
    @DynamicPropertySource static void storageRoot(DynamicPropertyRegistry properties) {
        try { AuthControllerTest.database(properties,SCHEMA); } catch(Exception exception) { throw new IllegalStateException(exception); }
        properties.add("archive.files.root",FILE_ROOT::toString);
    }
    @AfterAll static void cleanupSchema() throws Exception { AuthControllerTest.cleanup(SCHEMA); }
    @AfterAll static void removeTestFiles() throws Exception {
        if(Files.exists(FILE_ROOT)) try(var paths=Files.walk(FILE_ROOT)) {
            for(Path path:paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }
    @Test void employeeReadsMetadataWhileOnlyArchiveAdminCanMutateAndApprove() throws Exception {
        String employee=login("demo.employee"),admin=login("demo.archive");
        String metadata="{\"title\":\"Test record\",\"description\":\"Metadata only\",\"category\":\"Records\"}";
        mvc.perform(post("/api/v1/archives").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Second record\",\"description\":\"Other metadata\",\"category\":\"Records\"}"))
            .andExpect(status().isOk());
        mvc.perform(post("/api/v1/archives").header("Authorization","Bearer "+employee).contentType(MediaType.APPLICATION_JSON).content(metadata))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        String created=mvc.perform(post("/api/v1/archives").header("Authorization","Bearer "+admin).contentType(MediaType.APPLICATION_JSON).content(metadata))
            .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("OK")).andExpect(jsonPath("$.data.id").isNumber())
            .andReturn().getResponse().getContentAsString();
        long id=mapper.readTree(created).path("data").path("id").asLong();
        mvc.perform(get("/api/v1/archives").header("Authorization","Bearer "+employee).param("page","0").param("size","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.records[0].title").value("Test record"))
            .andExpect(jsonPath("$.data.total").value(2)).andExpect(jsonPath("$.data.page").value(0)).andExpect(jsonPath("$.data.size").value(1));
        mvc.perform(get("/api/v1/archives").header("Authorization","Bearer "+employee).param("page","1").param("size","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.records[0].title").value("Second record"));
        mvc.perform(get("/api/v1/archives").header("Authorization","Bearer "+employee).param("page","0").param("size","101"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/v1/archives/"+id).header("Authorization","Bearer "+employee))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.description").value("Metadata only"))
            .andExpect(jsonPath("$.data.versions").isEmpty()).andExpect(jsonPath("$.data.storagePath").doesNotExist());
        mvc.perform(put("/api/v1/archives/"+id).header("Authorization","Bearer "+employee).param("rowVersion","0")
                .contentType(MediaType.APPLICATION_JSON).content(metadata)).andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/archives/"+id).header("Authorization","Bearer "+admin).param("rowVersion","0")
                .contentType(MediaType.APPLICATION_JSON).content(metadata)).andExpect(status().isOk());
        var file=new MockMultipartFile("file","record.txt","text/plain","private body".getBytes());
        String version=mvc.perform(multipart("/api/v1/archives/"+id+"/versions").file(file).header("Authorization","Bearer "+admin))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.filename").value("record.txt"))
            .andReturn().getResponse().getContentAsString();
        long versionId=mapper.readTree(version).path("data").path("id").asLong();
        mvc.perform(post("/api/v1/archives/"+id+"/submit-review").header("Authorization","Bearer "+admin)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/archives/"+id+"/approve").header("Authorization","Bearer "+admin).param("versionId",Long.toString(versionId)))
            .andExpect(status().isOk());
        mvc.perform(get("/api/v1/archives/"+id).header("Authorization","Bearer "+employee))
            .andExpect(jsonPath("$.data.status").value("AVAILABLE"))
            .andExpect(jsonPath("$.data.currentVersionId").value(versionId))
            .andExpect(jsonPath("$.data.versions[0].filename").value("record.txt"));
    }
}
