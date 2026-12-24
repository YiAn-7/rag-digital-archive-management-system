package cn.edu.archive.archive.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

@Component
public class ArchiveFileStorage {
    private final Path root;
    private final long maxBytes;
    public ArchiveFileStorage(@Value("${archive.files.root:D:/archive-rag-files}") String root,
                              @Value("${archive.files.max-bytes:20971520}") long maxBytes) {
        this.root = Path.of(root).toAbsolutePath().normalize(); this.maxBytes = maxBytes;
    }
    public StagedFile prepare(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank() || name.contains("..") || name.contains("/") || name.contains("\\") || Path.of(name).getFileName() == null || !Path.of(name).getFileName().toString().equals(name)) throw bad();
        String lower = name.toLowerCase(Locale.ROOT);
        String media = switch (lower.substring(lower.lastIndexOf('.') + 1)) { case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"; case "txt" -> "text/plain"; case "pdf" -> "application/pdf"; default -> throw bad(); };
        if (file.isEmpty() || file.getSize() > maxBytes) throw bad();
        String key = UUID.randomUUID().toString();
        Path dir = root.resolve(key.substring(0, 2)); Path target = dir.resolve(key);
        try {
            rejectLinkedPath(root);
            Files.createDirectories(dir);
            rejectLinkedPath(root);
            if (!dir.startsWith(root) || !target.startsWith(root)) throw bad();
            Path temp = Files.createTempFile(dir, ".upload-", ".tmp");
            MessageDigest digest = MessageDigest.getInstance("SHA-256"); long bytes;
            try (InputStream input = file.getInputStream(); var output = Files.newOutputStream(temp)) {
                byte[] buffer = new byte[8192]; int count; bytes = 0;
                while ((count = input.read(buffer)) >= 0) { bytes += count; if (bytes > maxBytes) { Files.deleteIfExists(temp); throw bad(); } digest.update(buffer, 0, count); output.write(buffer, 0, count); }
            }
            return new StagedFile(key, temp, target, HexFormat.of().formatHex(digest.digest()), bytes, media);
        } catch (IOException | NoSuchAlgorithmException ex) { throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR); }
    }
    private void rejectLinkedPath(Path path) {
        Path cursor=path.getRoot();
        for (Path part:path) {
            cursor=cursor.resolve(part);
            if (Files.exists(cursor,LinkOption.NOFOLLOW_LINKS) && Files.isSymbolicLink(cursor)) throw bad();
        }
    }
    public void finalizeFile(StagedFile file) {
        try { Files.move(file.tempPath(), file.targetPath(), StandardCopyOption.ATOMIC_MOVE); }
        catch (IOException ex) { discard(file); throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR); }
    }
    public void discard(StagedFile file) {
        try { Files.deleteIfExists(file.tempPath()); Files.deleteIfExists(file.targetPath()); }
        catch (IOException ignored) { }
    }
    private ResponseStatusException bad() { return new ResponseStatusException(HttpStatus.BAD_REQUEST); }
    public record StagedFile(String storageKey, Path tempPath, Path targetPath, String sha256, long sizeBytes, String mediaType) { }
}
