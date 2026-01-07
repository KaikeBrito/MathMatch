package com.example.mathmatch.modules.review.dto;

import lombok.Builder;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class ReviewResponseDTO {
    private UUID id;
    private String studentName;
    private Integer rating;
    private String comment;
    private LocalDateTime createdAt;
}