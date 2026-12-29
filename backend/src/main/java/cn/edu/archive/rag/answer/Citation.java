package cn.edu.archive.rag.answer;

public record Citation(long archiveId, String archiveName, long versionId, String versionLabel,
                       String quote, int pageNumber, int paragraphStart, int paragraphEnd, String chunkId) { }
