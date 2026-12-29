package cn.edu.archive.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import cn.edu.archive.archive.model.ArchivePage;
import cn.edu.archive.archive.service.ArchiveService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/** Caches only the shared public archive directory; all errors fall back to MySQL. */
@Service
public class RedisCacheConfig {
    private static final String PREFIX = "archive:public-directory:v1:";
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final ArchiveService archives;

    public RedisCacheConfig(StringRedisTemplate redis, ObjectMapper mapper, ArchiveService archives) {
        this.redis = redis; this.mapper = mapper; this.archives = archives;
    }

    public ArchivePage<Map<String, Object>> list(String query, int page, int size) {
        String normalizedQuery = query == null ? "" : query;
        String key = PREFIX + key(normalizedQuery, page, size);
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) return mapper.readValue(cached, new TypeReference<>() { });
        } catch (DataAccessException | java.io.IOException ignored) { }
        ArchivePage<Map<String, Object>> result = archives.list(normalizedQuery, page, size);
        try { redis.opsForValue().set(key, mapper.writeValueAsString(result), Duration.ofSeconds(45)); }
        catch (DataAccessException | java.io.IOException ignored) { }
        return result;
    }

    public void invalidatePublicDirectory() {
        try {
            var keys = redis.keys(PREFIX + "*");
            if (keys != null && !keys.isEmpty()) redis.delete(keys);
        } catch (DataAccessException ignored) { }
    }

    private String key(String query, int page, int size) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(query.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash) + ":" + page + ":" + size;
        } catch (java.security.NoSuchAlgorithmException exception) { throw new IllegalStateException("SHA-256 unavailable", exception); }
    }
}
