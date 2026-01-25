package com.example.mathmatch.modules.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import java.util.UUID;

@Builder
public record AuthResponse(
    @JsonProperty("access_token")
    String accessToken,

    @JsonProperty("refresh_token")
    String refreshToken,

    UUID userId,
    String name,
    String role
) {}