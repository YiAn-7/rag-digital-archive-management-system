package cn.edu.archive.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ApiContractTest.ContractController.class, ApiContractTest.OutsideController.class, AuthTestConfiguration.class})
class ApiContractTest {
    @Autowired MockMvc mvc;

    @Test void successIsEnvelopedAndRequestTraceIsCorrelated() throws Exception {
        mvc.perform(get("/api/v1/contract/success").with(user("synthetic")).header("X-Trace-Id", "synthetic-123"))
            .andExpect(status().isOk()).andExpect(header().string("X-Trace-Id", "synthetic-123"))
            .andExpect(jsonPath("$.code").value("OK")).andExpect(jsonPath("$.message").value("Success"))
            .andExpect(jsonPath("$.data.value").value("ready")).andExpect(jsonPath("$.traceId").value("synthetic-123"));
    }
    @Test void validationFailureIsSafe() throws Exception {
        mvc.perform(post("/api/v1/contract/validate").with(user("synthetic")).contentType("application/json").content("{\"name\":\"\"}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.data").isEmpty()).andExpect(jsonPath("$.traceId").isNotEmpty());
    }
    @Test void malformedJsonIsBadRequest() throws Exception {
        mvc.perform(post("/api/v1/contract/validate").with(user("synthetic")).contentType("application/json").content("{"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
    @Test void unauthenticatedRequestUsesSafeEnvelope() throws Exception {
        mvc.perform(get("/api/v1/contract/success"))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
            .andExpect(jsonPath("$.traceId").isNotEmpty());
    }
    @Test void invalidBasicCredentialsUseSafeEnvelope() throws Exception {
        mvc.perform(get("/api/v1/contract/success").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic("no-such-user", "synthetic-secret")))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
    @Test void deniedRequestUsesSafeEnvelope() throws Exception {
        mvc.perform(get("/api/v1/contract/admin").with(user("synthetic").roles("EMPLOYEE")))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
    @Test void unexpectedFailureDoesNotDiscloseInternalDetails() throws Exception {
        MvcResult result = assertDoesNotThrow(() -> mvc.perform(get("/api/v1/contract/fail").with(user("synthetic")))
            .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
            .andExpect(jsonPath("$.message").value("Internal server error")).andReturn());
        assertThat(result.getResponse().getContentAsString()).doesNotContain("SELECT", "api-key", "IllegalStateException", "stackTrace");
    }
    @Test void invalidTraceIsReplacedAndEachRequestHasItsOwnTrace() throws Exception {
        var first = mvc.perform(get("/api/v1/health").header("X-Trace-Id", "unsafe value"))
            .andExpect(status().isOk()).andReturn().getResponse().getHeader("X-Trace-Id");
        var second = mvc.perform(get("/api/v1/health")).andReturn().getResponse().getHeader("X-Trace-Id");
        assertThat(first).matches("[a-f0-9-]{36}").isNotEqualTo(second);
        assertThat(org.slf4j.MDC.get("traceId")).isNull();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"400,INVALID_REQUEST", "401,UNAUTHENTICATED", "403,ACCESS_DENIED", "404,NOT_FOUND", "409,CONFLICT", "500,INTERNAL_ERROR", "418,INTERNAL_ERROR"})
    void businessStatusUsesStableSafeContract(int status, String code) throws Exception {
        var result = mvc.perform(get("/api/v1/contract/business/" + status).with(user("synthetic")))
            .andExpect(status().is(status == 418 ? 500 : status)).andExpect(jsonPath("$.code").value(code)).andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotContain("secret", "SELECT");
    }
    @Test void missingRouteAndWrongMethodRemainSafe() throws Exception {
        mvc.perform(get("/api/v1/no-such-resource").with(user("synthetic")))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(post("/api/v1/contract/success").with(user("synthetic")))
            .andExpect(status().isMethodNotAllowed()).andExpect(jsonPath("$.code").value("REQUEST_REJECTED"));
    }
    @Test void constraintAndAuthenticationFailuresAreMapped() throws Exception {
        mvc.perform(get("/api/v1/contract/constraint").with(user("synthetic")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/v1/contract/authentication").with(user("synthetic")))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
    @Test void textAndExplicitResponsesKeepOneEnvelope() throws Exception {
        mvc.perform(get("/api/v1/contract/text").with(user("synthetic")))
            .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("application/json"))
            .andExpect(jsonPath("$.data").value("ready"));
        mvc.perform(get("/api/v1/contract/explicit").with(user("synthetic")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data").value("ready"));

    }
    @Test void applicationRestOutsideApiUsesFourFieldEnvelope() throws Exception {
        mvc.perform(get("/outside-contract").with(user("synthetic")).header("X-Trace-Id", "additional-123"))
            .andExpect(status().isOk()).andExpect(jsonPath("$", org.hamcrest.Matchers.aMapWithSize(4)))
            .andExpect(jsonPath("$.code").value("OK")).andExpect(jsonPath("$.message").value("Success"))
            .andExpect(jsonPath("$.data.value").value("outside"))
            .andExpect(jsonPath("$.traceId").value("additional-123"));
    }
    @Test void operationalEndpointRetainsItsContract() throws Exception {
        mvc.perform(get("/actuator").with(user("synthetic")))
            .andExpect(status().isOk()).andExpect(jsonPath("$._links.self.href").exists())
            .andExpect(jsonPath("$.code").doesNotExist());
    }    @Test void validatedPayloadIsEnveloped() throws Exception {
        mvc.perform(post("/api/v1/contract/validate").with(user("synthetic")).contentType("application/json").content("{\"name\":\"synthetic\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("synthetic"));
    }
    @RestController
    @RequestMapping("/api/v1/contract")
    static class ContractController {
        @GetMapping("/success") Map<String,String> success() { return Map.of("value", "ready"); }
        @PostMapping("/validate") Map<String,String> validate(@Valid @RequestBody Input input) { return Map.of("name", input.name()); }
        @PreAuthorize("hasRole('ADMIN')") @GetMapping("/admin") Map<String,String> admin() { return Map.of("value", "admin"); }
        @GetMapping("/text") String text() { return "ready"; }
        @GetMapping("/explicit") cn.edu.archive.common.api.ApiResponse<String> explicit(jakarta.servlet.http.HttpServletRequest request) {
            return new cn.edu.archive.common.api.ApiResponse<>("OK", "Success", "ready", (String) request.getAttribute(cn.edu.archive.common.trace.TraceIdFilter.ATTRIBUTE));
        }
        @GetMapping("/business/{status}") Object business(@PathVariable int status) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatusCode.valueOf(status), "SELECT api-key=secret");
        }
        @GetMapping("/constraint") Object constraint() { throw new jakarta.validation.ConstraintViolationException("secret", java.util.Set.of()); }
        @GetMapping("/authentication") Object authentication() { throw new org.springframework.security.authentication.BadCredentialsException("secret"); }
        @GetMapping("/fail") Object fail() { throw new IllegalStateException("SELECT password api-key=synthetic-secret"); }
    }
    @RestController
    static class OutsideController {
        @GetMapping("/outside-contract") Map<String,String> outside() { return Map.of("value", "outside"); }
    }
    record Input(@NotBlank String name) { }
}
