package cn.edu.archive.rag.parse;

import java.util.List;

public record ParsedDocument(List<ParsedBlock> blocks) {
    public ParsedDocument {
        blocks = List.copyOf(blocks);
    }
}
