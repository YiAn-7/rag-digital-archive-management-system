package cn.edu.archive.rag.parse;

public record ParsedBlock(String text, int pageNumber, int paragraphNumber) {
    public ParsedBlock {
        if (text == null || text.isBlank() || pageNumber < 1 || paragraphNumber < 1) {
            throw new IllegalArgumentException("Parsed block requires text and positive locations");
        }
    }
}
