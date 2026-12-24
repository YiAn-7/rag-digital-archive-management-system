package cn.edu.archive.auth.security;

import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.auth.service.AuthService;
import cn.edu.archive.common.error.ApiError;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Date;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final AuthService auth;
    private final ObjectMapper mapper;
    public JwtAuthenticationFilter(JwtService jwt, AuthService auth, ObjectMapper mapper) {
        this.jwt = jwt;
        this.auth = auth;
        this.mapper = mapper;
    }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null) {
            try {
                if (!header.startsWith("Bearer ") || header.length() <= 7) throw new JwtException("Invalid token");
                var claims = jwt.parse(header.substring(7));
                if (!claims.keySet().equals(java.util.Set.of("userId", "sub", "iat", "exp"))) throw new JwtException("Invalid token");
                Date issuedAt = claims.getIssuedAt();
                Date expiresAt = claims.getExpiration();
                if (issuedAt == null) throw new JwtException("Invalid token");
                if (expiresAt == null) throw new JwtException("Invalid token");
                if (issuedAt.toInstant().isAfter(Instant.now().plusSeconds(30))) throw new JwtException("Invalid token");
                Object claimId = claims.get("userId");
                if (!(claimId instanceof Number)) throw new JwtException("Invalid token");
                long id = ((Number) claimId).longValue();
                String subject = claims.getSubject();
                if (subject == null || subject.isBlank()) throw new JwtException("Invalid token");
                if (id <= 0) throw new JwtException("Invalid token");
                CurrentUser user = auth.loadUser(id);
                if (!user.name().equals(subject)) throw new JwtException("Invalid token");
                var authorities = user.roles().stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList();
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, authorities));
            } catch (JwtException | IllegalArgumentException | org.springframework.security.core.AuthenticationException exception) {
                SecurityContextHolder.clearContext();
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType("application/json");
                mapper.writeValue(response.getOutputStream(), ApiError.UNAUTHENTICATED.response(request));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
