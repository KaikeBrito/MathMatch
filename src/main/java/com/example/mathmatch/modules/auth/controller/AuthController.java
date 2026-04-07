package com.example.mathmatch.modules.auth.controller;

import java.util.Collections;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.mathmatch.config.security.RateLimit;
import com.example.mathmatch.modules.auth.dto.AuthResponse;
import com.example.mathmatch.modules.auth.dto.LoginRequest;
import com.example.mathmatch.modules.auth.dto.RefreshTokenRequest;
import com.example.mathmatch.modules.auth.dto.ResetPasswordRequestDTO;
import com.example.mathmatch.modules.auth.dto.SignupRequest;
import com.example.mathmatch.modules.auth.service.AuthService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Cadastro, login, refresh token, verificação de e-mail e recuperação de senha")
public class AuthController {

    private final AuthService service;

    @PostMapping("/signup")
    @RateLimit(requests = 3, windowInSeconds = 3600)
    @Operation(summary = "Cadastro de usuário", description = "Cria conta e retorna access + refresh tokens (optimistic login).")
    public ResponseEntity<AuthResponse> signup(@RequestBody @Valid SignupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.signup(request));
    }

    @PostMapping("/login")
    @RateLimit(requests = 5, windowInSeconds = 60)
    @Operation(summary = "Login", description = "Autentica credenciais e retorna par de tokens (access + refresh).")
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request) {
        return ResponseEntity.ok(service.login(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Renovar access token", description = "Recebe um refresh token válido e retorna novo access token.")
    public ResponseEntity<AuthResponse> refresh(@RequestBody @Valid RefreshTokenRequest request) {
        return ResponseEntity.ok(service.refreshToken(request));
    }

    @GetMapping("/confirm")
    @Operation(summary = "Confirmar e-mail", description = "Valida token de confirmação e ativa a conta.")
    public ResponseEntity<Map<String, String>> confirm(@RequestParam("token") String token) {
        String message = service.confirmToken(token);
        return ResponseEntity.ok(Collections.singletonMap("message", message));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "Solicitar recuperação de senha", description = "Envia e-mail com link de reset se o usuário existir.")
    public ResponseEntity<Map<String, String>> forgotPassword(@RequestBody Map<String, String> payload) {
        String email = payload.get("email");
        service.forgotPassword(email);

        return ResponseEntity.ok(Collections.singletonMap("message", "Se o email existir, um link de recuperação foi enviado."));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Redefinir senha", description = "Valida token de recuperação e aplica nova senha.")
    public ResponseEntity<Map<String, String>> resetPassword(@RequestBody @Valid ResetPasswordRequestDTO request) {
        service.resetPassword(request);
        return ResponseEntity.ok(Collections.singletonMap("message", "Senha redefinida com sucesso"));
    }
}