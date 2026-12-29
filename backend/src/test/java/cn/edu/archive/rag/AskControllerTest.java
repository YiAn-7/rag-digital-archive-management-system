package cn.edu.archive.rag;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.edu.archive.auth.AuthControllerTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

class AskControllerTest extends AuthControllerTest {
    private static final String SCHEMA = newSchema();

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry properties) throws Exception { database(properties, SCHEMA); }

    @AfterAll
    static void cleanupSchema() throws Exception { cleanup(SCHEMA); }

    @Test
    void requiresLoginAndRefusesWithoutAuthorizedEvidenceWithoutCallingOnlineModels() throws Exception {
        mvc.perform(post("/api/v1/rag/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is the retention period?\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        String employee = login("demo.employee");
        mvc.perform(post("/api/v1/rag/ask").header("Authorization", "Bearer " + employee)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v1/rag/ask").header("Authorization", "Bearer " + employee)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is the retention period?\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.refused").value(true))
                .andExpect(jsonPath("$.data.citations").isEmpty()).andExpect(jsonPath("$.data.traceId").isNotEmpty())
                .andExpect(jsonPath("$.data.answer").value("在当前有权访问的档案中没有足够依据回答这个问题。"));
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM rag_qa_record WHERE user_id=101 AND refused=1", Integer.class)).isEqualTo(1);
    }
}
