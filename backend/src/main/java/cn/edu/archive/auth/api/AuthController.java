package cn.edu.archive.auth.api;

import cn.edu.archive.auth.model.CurrentUser;
import cn.edu.archive.auth.service.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth) { this.auth = auth; }
    @PostMapping("/login") public AuthService.LoginResult login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request.username(), request.password());
    }
    @GetMapping("/me") public CurrentUser me(Authentication authentication) {
        return (CurrentUser) authentication.getPrincipal();
    }
    public record LoginRequest(@NotBlank String username, @NotBlank String password) { }
}
