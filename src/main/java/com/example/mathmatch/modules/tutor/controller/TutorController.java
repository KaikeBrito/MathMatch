package com.example.mathmatch.modules.tutor.controller;

import com.example.mathmatch.config.security.RateLimit;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.tutor.dto.AvailabilityRequest;
import com.example.mathmatch.modules.tutor.dto.AvailabilityResponse;
import com.example.mathmatch.modules.tutor.dto.TutorProfileRequest;
import com.example.mathmatch.modules.tutor.dto.TutorResponse;
import com.example.mathmatch.modules.tutor.service.TutorService;
import com.example.mathmatch.shared.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tutors")
@RequiredArgsConstructor
@Tag(name = "Tutors", description = "Catálogo de tutores, perfil, disponibilidade e avatar")
public class TutorController {

    private final TutorService service;

    @GetMapping
    @RateLimit(requests = 60, windowInSeconds = 60)
    public ResponseEntity<PageResponse<TutorResponse>> search(
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) Integer maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(service.searchTutors(subject, maxPrice, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TutorResponse> getTutorById(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getProfile(id));
    }

    @GetMapping("/featured")
    public ResponseEntity<List<TutorResponse>> featured(
            @RequestParam(defaultValue = "6") int limit
    ) {
        int safeLimit = Math.min(Math.max(limit, 1), 12);
        return ResponseEntity.ok(service.getFeaturedTutors(PageRequest.of(0, safeLimit)));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<TutorResponse> getMyProfile(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.getProfile(user.getId()));
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<TutorResponse> updateMyProfile(
            @AuthenticationPrincipal User user, 
            @RequestBody @Valid TutorProfileRequest request
    ) {
        return ResponseEntity.ok(service.updateProfile(user.getId(), request));
    }

    @PatchMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('TUTOR')")
    @RateLimit(requests = 3, windowInSeconds = 3600)
    public ResponseEntity<TutorResponse> uploadAvatar(
            @AuthenticationPrincipal User user,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(service.uploadAvatar(user.getId(), file));
    }

    @GetMapping("/{tutorId}/availability")
    public ResponseEntity<List<AvailabilityResponse>> getTutorAvailability(@PathVariable UUID tutorId) {
        return ResponseEntity.ok(service.getAvailableSlots(tutorId));
    }

    @GetMapping("/me/availability")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<List<AvailabilityResponse>> getMyAvailability(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.getMyFutureSlots(user.getId()));
    }

    @PostMapping("/me/availability")
    @PreAuthorize("hasRole('TUTOR')")
    @RateLimit(requests = 30, windowInSeconds = 60)
    public ResponseEntity<Void> addAvailability(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid AvailabilityRequest request
    ) {
        service.addAvailability(user.getId(), request);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/me/availability/{slotId}")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<Void> deleteAvailability(
            @AuthenticationPrincipal User user,
            @PathVariable UUID slotId
    ) {
        service.deleteAvailability(user.getId(), slotId);
        return ResponseEntity.noContent().build();
    }
}