package com.example.mathmatch.modules.review.controller;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.review.dto.CreateReviewDTO;
import com.example.mathmatch.modules.review.dto.ReviewResponseDTO;
import com.example.mathmatch.modules.review.service.ReviewService;
import com.example.mathmatch.shared.dto.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/reviews")
@RequiredArgsConstructor
@Tag(name = "Reviews", description = "Avaliações de aulas por alunos")
public class ReviewController {

    private final ReviewService reviewService;

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<Void> createReview(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid CreateReviewDTO request
    ) {
        reviewService.createReview(user.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
    
    @GetMapping("/tutor/{tutorId}")
    public ResponseEntity<PageResponse<ReviewResponseDTO>> getTutorReviews(
            @PathVariable UUID tutorId,
            @ParameterObject @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(reviewService.getReviewsByTutor(tutorId, pageable));
    }
}