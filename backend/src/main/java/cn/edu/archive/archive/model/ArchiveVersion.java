package cn.edu.archive.archive.model;

import java.time.LocalDateTime;

public record ArchiveVersion(long id, int versionNumber, String filename, String status, LocalDateTime createdAt) { }
