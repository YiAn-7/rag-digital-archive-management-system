package cn.edu.archive.rag.parse;

import java.nio.file.Path;

public interface DocumentParser {
    ParsedDocument parse(Path trustedFile);
}
