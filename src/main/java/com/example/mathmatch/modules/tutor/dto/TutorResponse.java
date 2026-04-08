package com.example.mathmatch.modules.tutor.dto;

import java.io.Serializable;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import lombok.Builder;

@Builder
@JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, property = "@class")
public record TutorResponse(
    UUID id,
    String name,
    String bio,
    Long hourlyRateCents,
    List<String> subjects,
    boolean verified,
    String verificationStatus,
    String photoUrl,
    Double rating,
    Integer reviews
) implements Serializable {
    private static final long serialVersionUID = 2L;
}