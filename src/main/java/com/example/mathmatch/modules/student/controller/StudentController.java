package com.example.mathmatch.modules.student.controller;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.student.dto.StudentDashboardResponseDTO;
import com.example.mathmatch.modules.student.dto.StudentPaymentsResponseDTO;
import com.example.mathmatch.modules.student.dto.StudentProfileResponseDTO;
import com.example.mathmatch.modules.student.dto.StudentSubjectsResponseDTO;
import com.example.mathmatch.modules.student.dto.UpdateStudentPaymentsRequestDTO;
import com.example.mathmatch.modules.student.dto.UpdateStudentProfileRequestDTO;
import com.example.mathmatch.modules.student.service.StudentDashboardService;
import com.example.mathmatch.modules.student.service.StudentPaymentsService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/students/me")
@RequiredArgsConstructor
@Tag(name = "Students", description = "Dashboard, perfil, matérias e pagamentos do aluno")
public class StudentController {

    private final StudentDashboardService dashboardService;
    private final StudentPaymentsService paymentsService;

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

    @GetMapping("/payments")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StudentPaymentsResponseDTO> getMyPayments(
            @AuthenticationPrincipal User currentUser,
            @RequestParam(defaultValue = "50") int limit
    ) {
        paymentsService.getOrCreateProfile(currentUser);
        return ResponseEntity.ok(paymentsService.getMyPayments(currentUser, limit));
    }

    @PatchMapping("/payments")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<StudentPaymentsResponseDTO> updateMyPayments(
            @AuthenticationPrincipal User currentUser,
            @RequestBody @Valid UpdateStudentPaymentsRequestDTO request
    ) {
        return ResponseEntity.ok(paymentsService.updatePreferredMethod(currentUser, request));
    }
}

