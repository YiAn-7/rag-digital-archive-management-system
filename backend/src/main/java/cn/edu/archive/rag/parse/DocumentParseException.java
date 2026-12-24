package cn.edu.archive.rag.parse;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class DocumentParseException extends ResponseStatusException {
    public DocumentParseException(HttpStatus status, String reason) {
        super(status, reason);
    }
}
