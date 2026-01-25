package com.example.mathmatch.modules.auth.dto;

import lombok.Builder;

@Builder
public record LoginRequest(
    String email,
    String password
) {}