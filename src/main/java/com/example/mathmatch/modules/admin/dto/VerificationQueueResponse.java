package com.example.mathmatch.modules.admin.dto;

import java.util.UUID;

import lombok.Builder;

@Builder
public record VerificationQueueResponse(
    UUID tutorId,
    String tutorName,
    String tutorEmail,
    String verificationStatus,
    int certificateCount,
    String photoUrl
) {}
