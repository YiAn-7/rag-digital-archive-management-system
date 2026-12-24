package cn.edu.archive.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final SecretKey key;
    private final Duration lifetime;
    public JwtService(@Value("${archive.jwt.signing-key}") String signingKey,
                      @Value("${archive.jwt.lifetime:PT30M}") Duration lifetime) {
        if (signingKey.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SIGNING_KEY must contain at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(signingKey.getBytes(StandardCharsets.UTF_8));
        this.lifetime = lifetime;
    }
    public IssuedToken issue(long userId, String username) {
        Instant now = Instant.now();
        Instant expires = now.plus(lifetime);
        String token = Jwts.builder().subject(username).claim("userId", userId)
                .issuedAt(Date.from(now)).expiration(Date.from(expires)).signWith(key).compact();
        return new IssuedToken(token, expires);
    }
    public Claims parse(String token) { return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload(); }
    public record IssuedToken(String accessToken, Instant expiresAt) { }
}
