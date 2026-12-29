package cn.edu.archive.rag.chunk;

import cn.edu.archive.rag.parse.ParsedBlock;
import cn.edu.archive.rag.parse.ParsedDocument;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DocumentChunker {
    private final int maxCodePoints;
    private final int overlapCodePoints;

    public DocumentChunker(@Value("${archive.rag.chunk-size:800}") int maxCodePoints,
                           @Value("${archive.rag.chunk-overlap:100}") int overlapCodePoints) {
        if (maxCodePoints < 1 || overlapCodePoints < 0 || overlapCodePoints >= maxCodePoints) {
            throw new IllegalArgumentException("Chunk size must be positive and overlap smaller than chunk size");
        }
        this.maxCodePoints = maxCodePoints;
        this.overlapCodePoints = overlapCodePoints;
    }

    public List<TextChunk> chunk(ParsedDocument document) {
        List<TextChunk> chunks = new ArrayList<>();
        List<ParsedBlock> pending = new ArrayList<>();
        int length = 0;
        for (ParsedBlock block : document.blocks()) {
            String text = block.text().strip();
            if (text.isEmpty()) continue;
            if (!pending.isEmpty() && pending.get(pending.size() - 1).pageNumber() != block.pageNumber()) {
                emit(chunks, pending);
                pending = new ArrayList<>();
                length = 0;
            }
            int points = text.codePointCount(0, text.length());
            int separator = pending.isEmpty() ? 0 : 1;
            if (!pending.isEmpty() && length + separator + points > maxCodePoints) {
                emit(chunks, pending);
                List<ParsedBlock> previous = pending;
                pending = new ArrayList<>();
                length = 0;
                int availableOverlap = maxCodePoints - points - 1;
                if (availableOverlap > 0) pending = overlap(previous, availableOverlap);
                length = joinedLength(pending);
                separator = pending.isEmpty() ? 0 : 1;
            }
            if (points + separator > maxCodePoints) {
                if (!pending.isEmpty()) emit(chunks, pending);
                pending.clear();
                length = 0;
                splitLong(chunks, block, text);
            } else {
                pending.add(block);
                length += separator + points;
            }
        }
        if (!pending.isEmpty()) emit(chunks, pending);
        return List.copyOf(chunks);
    }

    private void splitLong(List<TextChunk> chunks, ParsedBlock block, String text) {
        int[] points = text.codePoints().toArray();
        int start = 0;
        while (start < points.length) {
            int end = Math.min(points.length, start + maxCodePoints);
            String part = new String(points, start, end - start);
            chunks.add(create(part, chunks.size(), block.pageNumber(), block.paragraphNumber(), block.paragraphNumber()));
            if (end == points.length) break;
            start = end - overlapCodePoints;
        }
    }

    private List<ParsedBlock> overlap(List<ParsedBlock> blocks, int maximumOverlap) {
        if (overlapCodePoints == 0 || maximumOverlap < 1 || blocks.isEmpty()) return new ArrayList<>();
        List<ParsedBlock> tail = new ArrayList<>();
        int length = 0;
        int targetLength = Math.min(overlapCodePoints, maximumOverlap);
        for (int index = blocks.size() - 1; index >= 0; index--) {
            ParsedBlock block = blocks.get(index);
            int blockLength = block.text().codePointCount(0, block.text().length());
            int separator = tail.isEmpty() ? 0 : 1;
            int remaining = targetLength - length - separator;
            if (remaining < 1) break;
            String text = blockLength > remaining
                    ? new String(block.text().codePoints().skip(blockLength - remaining).toArray(), 0, remaining)
                    : block.text();
            tail.add(0, new ParsedBlock(text, block.pageNumber(), block.paragraphNumber()));
            length += text.codePointCount(0, text.length()) + separator;
            if (blockLength > remaining) break;
        }
        return tail;
    }

    private int joinedLength(List<ParsedBlock> blocks) {
        return blocks.stream().mapToInt(block -> block.text().codePointCount(0, block.text().length())).sum()
                + Math.max(0, blocks.size() - 1);
    }

    private void emit(List<TextChunk> chunks, List<ParsedBlock> blocks) {
        String text = String.join(" ", blocks.stream().map(ParsedBlock::text).toList());
        chunks.add(create(text, chunks.size(), blocks.get(blocks.size() - 1).pageNumber(),
                blocks.get(0).paragraphNumber(), blocks.get(blocks.size() - 1).paragraphNumber()));
    }

    private TextChunk create(String text, int index, int page, int start, int end) {
        try {
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
            return new TextChunk(text, index, page, start, end, hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
