package cn.edu.archive.rag.index;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ArchiveVersionDocumentSource {
    private final JdbcTemplate jdbc;
    private final Path root;

    public ArchiveVersionDocumentSource(JdbcTemplate jdbc,
            @Value("${archive.files.root:D:/archive-rag-files}") String root) {
        this.jdbc = jdbc;
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    public Path pathForVersion(long versionId) {
        String key = jdbc.queryForObject("SELECT f.storage_key FROM archive_version v JOIN archive_file f ON f.id=v.file_id WHERE v.id=?",
                String.class, versionId);
        Path path = root.resolve(key.substring(0, 2)).resolve(key).normalize();
        if (!path.startsWith(root)) throw new IllegalArgumentException("Stored document path is invalid");
        return path;
    }

    public long archiveIdForVersion(long versionId) {
        Long archiveId = jdbc.queryForObject("SELECT archive_id FROM archive_version WHERE id=?", Long.class, versionId);
        if (archiveId == null || archiveId < 1) throw new IllegalArgumentException("Archive version is unavailable");
        return archiveId;
    }
}
