package ca.banklite.web;

import ca.banklite.security.AuthenticatedUser;
import ca.banklite.service.AuthService;
import ca.banklite.web.dto.AuthDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * A @RestController maps HTTP routes to methods - the equivalent of router.post('/login', handler)
 * in Express. Return values are converted to JSON automatically by Jackson.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Register a new customer (opens a chequing and a savings account)")
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @PostMapping("/login")
    @Operation(summary = "Log in and receive a JWT. 5 wrong passwords lock the sign-in for 15 minutes.")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoke the current JWT")
    public void logout(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        authService.logout(authorization.substring("Bearer ".length()));
    }

    @GetMapping("/me")
    @Operation(summary = "Current user profile")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser me) {
        return authService.me(me.id());
    }
}
