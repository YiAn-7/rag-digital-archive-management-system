package cn.edu.archive.auth.model;

import java.util.List;

public record CurrentUser(long id, String name, Long departmentId, List<String> roles) { }
