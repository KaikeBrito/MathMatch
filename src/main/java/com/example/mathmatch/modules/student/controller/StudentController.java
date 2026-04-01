package com.example.mathmatch.modules.student.controller;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.student.dto.StudentDashboardResponseDTO;
import com.example.mathmatch.modules.student.dto.StudentProfileResponseDTO;
import com.example.mathmatch.modules.student.dto.StudentSubjectsResponseDTO;
import com.example.mathmatch.modules.student.dto.UpdateStudentProfileRequestDTO;
import com.example.mathmatch.modules.student.service.StudentDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/students/me")
@RequiredArgsConstructor
public class StudentController {

    private final StudentDashboardService dashboardService;

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StudentDashboardResponseDTO> getMyDashboard(@AuthenticationPrincipal User currentUser) {
        dashboardService.getOrCreateProfile(currentUser);
        return ResponseEntity.ok(dashboardService.getMyDashboard(currentUser));
    }

    @GetMapping("/subjects")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StudentSubjectsResponseDTO> getMySubjects(@AuthenticationPrincipal User currentUser) {
        dashboardService.getOrCreateProfile(currentUser);
        return ResponseEntity.ok(dashboardService.getMySubjects(currentUser));
    }

    @GetMapping("/profile")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StudentProfileResponseDTO> getMyProfile(@AuthenticationPrincipal User currentUser) {
        dashboardService.getOrCreateProfile(currentUser);
        return ResponseEntity.ok(dashboardService.getMyProfile(currentUser));
    }

    @PatchMapping("/profile")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StudentProfileResponseDTO> updateMyProfile(
            @AuthenticationPrincipal User currentUser,
            @RequestBody @Valid UpdateStudentProfileRequestDTO request
    ) {
        return ResponseEntity.ok(dashboardService.updateMyProfile(currentUser, request));
    }
}

