package cn.edu.archive.auth.service;

import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.auth.security.JwtService;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private static final String UNKNOWN_USER_PASSWORD_HASH = "$2a$10$k.U.L7ilGDVhJ2hvmHqTmenToAfMnKrjd/V3cyniR2SGuOIAVfQcy";
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    public AuthService(JdbcTemplate jdbc, PasswordEncoder encoder, JwtService jwt) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.jwt = jwt;
    }
    public LoginResult login(String username, String password) {
        var rows = jdbc.query("SELECT id, username, password_hash, enabled, department_id FROM sys_user WHERE username = ?",
                (rs, row) -> new Account(rs.getLong("id"), rs.getString("username"), rs.getString("password_hash"),
                        rs.getBoolean("enabled"), (Long) rs.getObject("department_id")), username);
        String passwordHash = rows.isEmpty() ? UNKNOWN_USER_PASSWORD_HASH : rows.get(0).passwordHash();
        boolean passwordMatches = encoder.matches(password, passwordHash);
        if (rows.isEmpty() || !passwordMatches || !rows.get(0).enabled()) {
            throw new BadCredentialsException("Invalid credentials");
        }
        Account account = rows.get(0);
        var issued = jwt.issue(account.id(), account.username());
        return new LoginResult(issued.accessToken(), issued.expiresAt(), loadUser(account.id()));
    }
    public CurrentUser loadUser(long id) {
        var rows = jdbc.query("SELECT username, enabled, department_id FROM sys_user WHERE id = ?",
                (rs, row) -> new Account(id, rs.getString("username"), null, rs.getBoolean("enabled"), (Long) rs.getObject("department_id")), id);
        if (rows.isEmpty() || !rows.get(0).enabled()) throw new BadCredentialsException("Invalid credentials");
        Account user = rows.get(0);
        List<String> roles = jdbc.queryForList("SELECT r.code FROM sys_role r JOIN sys_user_role ur ON ur.role_id=r.id WHERE ur.user_id=? ORDER BY r.code", String.class, id);
        return new CurrentUser(id, user.username(), user.departmentId(), roles);
    }
    public record LoginResult(String accessToken, Instant expiresAt, CurrentUser user) { }
    private record Account(long id, String username, String passwordHash, boolean enabled, Long departmentId) { }
}
