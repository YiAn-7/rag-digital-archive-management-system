package cn.edu.archive.common.api;

import cn.edu.archive.common.trace.TraceIdFilter;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@RestControllerAdvice(basePackages = "cn.edu.archive")
public class ApiResponseAdvice implements ResponseBodyAdvice<Object> {
    private final ObjectMapper mapper;

    public ApiResponseAdvice(ObjectMapper mapper) { this.mapper = mapper; }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType mediaType,
            Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request,
            ServerHttpResponse response) {
        String path = request.getURI().getPath();
        if (path.equals("/api/v1/health") || body instanceof ApiResponse<?>) {
            return body;
        }
        var servletRequest = ((ServletServerHttpRequest) request).getServletRequest();
        var envelope = new ApiResponse<>("OK", "Success", body,
                (String) servletRequest.getAttribute(TraceIdFilter.ATTRIBUTE));
        if (StringHttpMessageConverter.class.isAssignableFrom(converterType)) {
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            try {
                return mapper.writeValueAsString(envelope);
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("Unable to serialize API response", exception);
            }
        }
        return envelope;
    }
}
