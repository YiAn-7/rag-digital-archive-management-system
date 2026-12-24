package cn.edu.archive.auth.security;

import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.auth.service.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import java.time.Instant;
import java.util.Date;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {
    @Test void missingIssueTimeIsRejectedWithSafeResponse() throws Exception {
        var claims = claims(null, Date.from(Instant.now().plusSeconds(60)), "demo.employee");
        assertRejected(claims);
    }
    @Test void missingExpirationIsRejectedWithSafeResponse() throws Exception {
        var claims = claims(Date.from(Instant.now()), null, "demo.employee");
        assertRejected(claims);
    }
    @Test void nullSubjectIsRejectedWithSafeResponse() throws Exception {
        var claims = claims(Date.from(Instant.now()), Date.from(Instant.now().plusSeconds(60)), null);
        assertRejected(claims);
    }
    private Claims claims(Date issuedAt, Date expiration, String subject) {
        Claims claims = mock(Claims.class);
        when(claims.keySet()).thenReturn(Set.of("userId", "sub", "iat", "exp"));
        when(claims.getIssuedAt()).thenReturn(issuedAt);
        when(claims.getExpiration()).thenReturn(expiration);
        when(claims.getSubject()).thenReturn(subject);
        when(claims.get("userId")).thenReturn(101L);
        return claims;
    }
    private void assertRejected(Claims claims) throws Exception {
        JwtService jwt = mock(JwtService.class);
        when(jwt.parse("signed")).thenReturn(claims);
        AuthService auth = mock(AuthService.class);
        when(auth.loadUser(101)).thenReturn(new CurrentUser(101, "demo.employee", 100L, java.util.List.of("EMPLOYEE")));
        var filter = new ExposedFilter(jwt, auth, new ObjectMapper());
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer signed");
        request.setAttribute(cn.edu.archive.common.trace.TraceIdFilter.ATTRIBUTE, "test-trace");
        var response = new MockHttpServletResponse();
        filter.run(request, response);
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("UNAUTHENTICATED", "test-trace");
        verifyNoInteractions(auth);
    }
    private static class ExposedFilter extends JwtAuthenticationFilter {
        ExposedFilter(JwtService jwt, AuthService auth, ObjectMapper mapper) { super(jwt, auth, mapper); }
        void run(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
            doFilterInternal(request, response, mock(FilterChain.class));
        }
    }
}
