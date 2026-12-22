package cn.edu.archive.common.api;

public record ApiResponse<T>(String code, String message, T data, String traceId) { }
