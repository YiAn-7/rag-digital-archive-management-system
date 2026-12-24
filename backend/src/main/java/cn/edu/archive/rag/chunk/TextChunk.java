package cn.edu.archive.rag.chunk;

public record TextChunk(String text, int chunkIndex, int pageNumber, int paragraphStart,
                        int paragraphEnd, String contentHash) { }
