package com.example.mathmatch.modules.tutor.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
@Builder
public class TutorResponse {
    private UUID id;
    private String name;
    private String bio;
    private Integer hourlyRateCents;
    private List<String> subjects;
    private boolean verified;
    private String photoUrl;
}