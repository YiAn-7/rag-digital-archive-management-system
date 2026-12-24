package cn.edu.archive.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class AuthControllerTest {
    static final String SCHEMA = "archive_auth_" + UUID.randomUUID().toString().replace("-", "");
    static final String BASE = System.getenv("MYSQL_TEST_URL");
    static final String USER = System.getenv().getOrDefault("MYSQL_TEST_USER", "root");
    static final String PASSWORD = System.getenv().getOrDefault("MYSQL_TEST_PASSWORD", "");
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) throws Exception {
        try (var connection = DriverManager.getConnection(BASE, USER, PASSWORD)) {
            connection.createStatement().execute("CREATE DATABASE " + SCHEMA);
        }
        properties.add("spring.datasource.url", () -> BASE + SCHEMA);
        properties.add("spring.datasource.username", () -> USER);
        properties.add("spring.datasource.password", () -> PASSWORD);
        properties.add("archive.jwt.signing-key", () -> "test-only-signing-key-at-least-32-bytes-long");
    }
    @AfterAll static void cleanup() throws Exception {
        try (var connection = DriverManager.getConnection(BASE, USER, PASSWORD)) {
            connection.createStatement().execute("DROP DATABASE " + SCHEMA);
        }
    }
    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper mapper;
    @Autowired protected JdbcTemplate jdbc;

    protected String login(String username) throws Exception {
        return mapper.readTree(mvc.perform(post("/api/v1/auth/login").contentType("application/json")
                .content(mapper.writeValueAsString(java.util.Map.of("username", username, "password", "password"))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.user.name").value(username))
            .andExpect(jsonPath("$", org.hamcrest.Matchers.aMapWithSize(4))).andReturn().getResponse().getContentAsString())
            .at("/data/accessToken").asText();
    }
    @Test void loginAndMeUseDatabaseIdentity() throws Exception {
        String token = login("demo.employee");
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("EMPLOYEE"))
            .andExpect(jsonPath("$.data.departmentId").value(100));
        JsonNode claims = mapper.readTree(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        assertThat(claims.properties()).extracting(java.util.Map.Entry::getKey)
            .containsExactlyInAnyOrder("userId", "sub", "iat", "exp");
    }
    @Test void wrongUnknownAndDisabledCredentialsAreSafe() throws Exception {
        for (String name : new String[]{"demo.employee", "unknown", "demo.disabled"}) {
            String password = name.equals("demo.employee") ? "wrong" : "password";
            mvc.perform(post("/api/v1/auth/login").contentType("application/json")
                    .content(mapper.writeValueAsString(java.util.Map.of("username", name, "password", password))))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.message").value("Authentication required"));
        }
    }
    @Test void absentAndInvalidTokensAreSafe() throws Exception {
        String valid = login("demo.employee");
        for (String header : new String[]{"", "Basic ZGVtbzpkZW1v", "Bearer broken", "Bearer " + valid.substring(0, valid.lastIndexOf('.') + 1) + "AAAA"}) {
            mvc.perform(get("/api/v1/auth/me").header("Authorization", header))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        }
    }
    @Test void loginValidationAndStatelessness() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType("application/json").content("{\"username\":\"\",\"password\":\"\"}"))
            .andExpect(status().isBadRequest());
        var result = mvc.perform(post("/api/v1/auth/login").contentType("application/json")
            .content("{\"username\":\"demo.employee\",\"password\":\"password\"}"))
            .andExpect(status().isOk()).andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test void expiredAndInvalidClaimsRemainSafeAndDeletedUsersLoseAccess() throws Exception {
        var key = io.jsonwebtoken.security.Keys.hmacShaKeyFor("test-only-signing-key-at-least-32-bytes-long".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var now = Instant.now();
        for (java.util.Map<String, Object> change : java.util.List.<java.util.Map<String,Object>>of(
                java.util.Map.of("exp", now.minusSeconds(60).getEpochSecond()),
                java.util.Map.of("sub", "wrong-user"), java.util.Map.of("sub", " "), java.util.Collections.singletonMap("sub", null),
                java.util.Map.of("userId", -1L), java.util.Map.of("userId", "invalid"),
                java.util.Map.of("iat", now.plusSeconds(60).getEpochSecond()),
                java.util.Map.of("extra", "claim"), java.util.Map.of("iat", "invalid"),
                java.util.Map.of("exp", "invalid"))) {
            var claims = new java.util.HashMap<String, Object>();
            claims.put("userId", 101L); claims.put("sub", "demo.employee");
            claims.put("iat", now.getEpochSecond()); claims.put("exp", now.plusSeconds(600).getEpochSecond());
            claims.putAll(change);
            String token = io.jsonwebtoken.Jwts.builder().content(mapper.writeValueAsBytes(claims)).signWith(key).compact();
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }
        for (String missing : java.util.List.of("userId", "sub", "iat", "exp")) {
            var claims = new java.util.HashMap<String, Object>();
            claims.put("userId", 101L); claims.put("sub", "demo.employee");
            claims.put("iat", java.util.Date.from(now)); claims.put("exp", java.util.Date.from(now.plusSeconds(600)));
            claims.remove(missing);
            String token = io.jsonwebtoken.Jwts.builder().claims(claims).signWith(key).compact();
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        }
        for (String nullable : java.util.List.of("iat", "exp")) {
            String claims = "{\"userId\":101,\"sub\":\"demo.employee\",\"iat\":" +
                    (nullable.equals("iat") ? "null" : Long.toString(now.getEpochSecond())) +
                    ",\"exp\":" + (nullable.equals("exp") ? "null" : Long.toString(now.plusSeconds(600).getEpochSecond())) + "}";
            String token = io.jsonwebtoken.Jwts.builder().content(claims).signWith(key).compact();
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer ")).andExpect(status().isUnauthorized());
        jdbc.update("INSERT INTO sys_user(id,username,password_hash) SELECT 106,'demo.deleted',password_hash FROM sys_user WHERE id=101");
        String token = login("demo.deleted");
        jdbc.update("DELETE FROM sys_user WHERE id=106");
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }
}
