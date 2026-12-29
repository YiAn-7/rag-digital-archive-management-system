package cn.edu.archive.auth.security;

import cn.edu.archive.common.error.ApiError;
import cn.edu.archive.audit.AuditService;
import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.common.trace.TraceIdFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean SecurityFilterChain applicationSecurity(HttpSecurity http, ObjectMapper mapper,
            JwtAuthenticationFilter jwtFilter, AuditService audit) throws Exception {
        return http.csrf(csrf -> csrf.disable()).httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable()).logout(logout -> logout.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/api/v1/health", "/api/v1/auth/login").permitAll()
                .requestMatchers("/api/v1/admin/users/**", "/api/v1/admin/roles/**").hasRole("SYSTEM_ADMIN")
                .requestMatchers("/api/v1/admin/**").hasAnyRole("SYSTEM_ADMIN", "ARCHIVE_ADMIN")
                .anyRequest().authenticated())
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, exception) -> writeError(ApiError.UNAUTHENTICATED, request, response, mapper))
                .accessDeniedHandler((request, response, exception) -> {
                    CurrentUser actor = (CurrentUser) org.springframework.security.core.context.SecurityContextHolder.getContext()
                            .getAuthentication().getPrincipal();
                    String traceId = java.util.Objects.toString(request.getAttribute(TraceIdFilter.ATTRIBUTE), "security-denied");
                    audit.record(actor.id(), "REQUEST_DENIED", "API_REQUEST", null, "DENIED", traceId);
                    writeError(ApiError.ACCESS_DENIED, request, response, mapper);
                }))
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class).build();
    }
    private void writeError(ApiError error, HttpServletRequest request, HttpServletResponse response,
                            ObjectMapper mapper) throws IOException {
        response.setStatus(error.status().value()); response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), error.response(request));
    }
}
