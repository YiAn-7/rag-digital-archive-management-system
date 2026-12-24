package cn.edu.archive.archive.model;

import java.util.List;

public record ArchivePage<T>(List<T> records, long total, int page, int size) { }
