package com.example.mathmatch.modules.admin.dto;

import java.util.List;
import java.util.UUID;

import com.example.mathmatch.modules.tutor.dto.CertificateResponse;

import lombok.Builder;

@Builder
public record VerificationDetailResponse(
    UUID tutorId,
    String tutorName,
    String tutorEmail,
    String bio,
    String verificationStatus,
    String photoUrl,
    List<CertificateResponse> certificates,
    List<ReviewHistoryResponse> reviewHistory
) {}
