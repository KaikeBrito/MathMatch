package com.example.mathmatch.modules.tutor.controller;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.tutor.dto.AvailabilityRequest;
import com.example.mathmatch.modules.tutor.dto.AvailabilityResponse;
import com.example.mathmatch.modules.tutor.dto.TutorProfileRequest;
import com.example.mathmatch.modules.tutor.dto.TutorResponse;
import com.example.mathmatch.modules.tutor.service.TutorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tutors")
@RequiredArgsConstructor
public class TutorController {

    private final TutorService service;

    @PutMapping("/me")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<TutorResponse> updateMyProfile(
            @AuthenticationPrincipal User user, 
            @RequestBody @Valid TutorProfileRequest request
    ) {
        return ResponseEntity.ok(service.updateProfile(user.getId(), request));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<TutorResponse> getMyProfile(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.getProfile(user.getId()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TutorResponse> getTutorById(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getProfile(id));
    }

    @PostMapping("/me/availability")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<Void> addAvailability(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid AvailabilityRequest request
    ) {
        service.addAvailability(user.getId(), request);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/me/availability")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<List<AvailabilityResponse>> getMyAvailability(
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(service.getMyFutureSlots(user.getId()));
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
    
    @GetMapping
    public ResponseEntity<Page<TutorResponse>> search(
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) Integer maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(service.searchTutors(subject, maxPrice, page, size));
    }
}