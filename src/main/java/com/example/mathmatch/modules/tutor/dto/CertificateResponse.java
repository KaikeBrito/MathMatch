package com.example.mathmatch.modules.tutor.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import lombok.Builder;

@Builder
public record CertificateResponse(
    UUID id,
    String type,
    String title,
    String institution,
    String fileUrl,
    String originalFileName,
    LocalDateTime uploadedAt
) {}
