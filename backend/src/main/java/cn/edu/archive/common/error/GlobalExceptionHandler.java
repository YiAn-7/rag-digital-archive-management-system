package cn.edu.archive.common.error;

import cn.edu.archive.audit.AuditService;
import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.common.trace.TraceIdFilter;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final AuditService audit;
    public GlobalExceptionHandler(AuditService audit){this.audit=audit;}

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return error(ApiError.VALIDATION_ERROR, (ServletWebRequest) request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        ApiError error = switch (status.value()) {
            case 400 -> ApiError.INVALID_REQUEST;
            case 404 -> ApiError.NOT_FOUND;
            default -> status.is5xxServerError() ? ApiError.INTERNAL_ERROR : ApiError.REQUEST_REJECTED;
        };
        return new ResponseEntity<>(error.response(((ServletWebRequest) request).getRequest()), headers, status);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<Object> constraintViolation(ConstraintViolationException exception, ServletWebRequest request) {
        return error(ApiError.VALIDATION_ERROR, request);
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Object> unauthenticated(AuthenticationException exception, ServletWebRequest request) {
        return error(ApiError.UNAUTHENTICATED, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> accessDenied(AccessDeniedException exception, ServletWebRequest request) {
        recordDenied(request);
        return error(ApiError.ACCESS_DENIED, request);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Object> businessFailure(ResponseStatusException exception, ServletWebRequest request) {
        ApiError error = switch (exception.getStatusCode().value()) {
            case 400 -> ApiError.INVALID_REQUEST;
            case 401 -> ApiError.UNAUTHENTICATED;
            case 403 -> ApiError.ACCESS_DENIED;
            case 404 -> ApiError.NOT_FOUND;
            case 409 -> ApiError.CONFLICT;
            case 502, 503 -> ApiError.SERVICE_UNAVAILABLE;
            default -> ApiError.INTERNAL_ERROR;
        };
        return error(error, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception exception, ServletWebRequest request) {
        // Log only the type because messages and stack traces may expose request data.
        LOG.error("Unhandled request exception of type {}", exception.getClass().getSimpleName());
        return error(ApiError.INTERNAL_ERROR, request);
    }

    private ResponseEntity<Object> error(ApiError error, ServletWebRequest request) {
        return ResponseEntity.status(error.status()).body(error.response(request.getRequest()));
    }

    private void recordDenied(ServletWebRequest request){
        try {
            var authentication=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            Object principal=authentication==null?null:authentication.getPrincipal();
            Long actor=principal instanceof CurrentUser user?user.id():null;
            Object trace=request.getRequest().getAttribute(TraceIdFilter.ATTRIBUTE);
            audit.record(actor,"REQUEST_DENIED","API_REQUEST",null,"DENIED",trace instanceof String value&&!value.isBlank()?value:"access-denied");
        } catch(RuntimeException ignored) { }
    }
}
