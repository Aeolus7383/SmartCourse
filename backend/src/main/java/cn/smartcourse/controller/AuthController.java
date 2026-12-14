package cn.smartcourse.controller;

import cn.smartcourse.common.ApiResponse;
import cn.smartcourse.service.SessionService;
import cn.smartcourse.vo.UserView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final SessionService sessions;

    public AuthController(SessionService sessions) {
        this.sessions = sessions;
    }

    public record Login(
        @NotBlank @Size(max = 64) String username,
        @NotBlank @Size(max = 128) String password
    ) {}

    @PostMapping("/login")
    public ApiResponse<SessionService.Session> login(@RequestBody @Valid Login input) {
        return ApiResponse.ok(sessions.login(input.username(), input.password()));
    }

    @GetMapping("/me")
    public ApiResponse<UserView> me(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(sessions.current(jwt));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@AuthenticationPrincipal Jwt jwt) {
        sessions.logout(jwt);
        return ApiResponse.ok(null);
    }
}
