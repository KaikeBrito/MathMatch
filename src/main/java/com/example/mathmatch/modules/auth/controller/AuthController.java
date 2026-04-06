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

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService service;

    @PostMapping("/signup")
    @RateLimit(requests = 3, windowInSeconds = 3600)
    public ResponseEntity<AuthResponse> signup(@RequestBody @Valid SignupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.signup(request));
    }

    @PostMapping("/login")
    @RateLimit(requests = 5, windowInSeconds = 60) 
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request) {
        return ResponseEntity.ok(service.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@RequestBody @Valid RefreshTokenRequest request) {
        return ResponseEntity.ok(service.refreshToken(request));
    }

    @GetMapping("/confirm")
    public ResponseEntity<String> confirm(@RequestParam("token") String token) {
        return ResponseEntity.ok(service.confirmToken(token));
    }
    
    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(@RequestBody Map<String, String> payload) {
        String email = payload.get("email");
        service.forgotPassword(email);
        
        return ResponseEntity.ok(Collections.singletonMap("message", "Se o email existir, um link de recuperação foi enviado."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@RequestBody @Valid ResetPasswordRequestDTO request) {
        service.resetPassword(request);
        return ResponseEntity.ok(Collections.singletonMap("message", "Senha redefinida com sucesso"));
    }
}