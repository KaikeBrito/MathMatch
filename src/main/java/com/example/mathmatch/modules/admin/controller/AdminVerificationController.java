package com.example.mathmatch.modules.admin.controller;

import java.util.List;
import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.mathmatch.modules.admin.dto.ReviewActionRequest;
import com.example.mathmatch.modules.admin.dto.ReviewHistoryResponse;
import com.example.mathmatch.modules.admin.dto.VerificationDetailResponse;
import com.example.mathmatch.modules.admin.dto.VerificationQueueResponse;
import com.example.mathmatch.modules.admin.service.AdminVerificationService;
import com.example.mathmatch.shared.dto.PageResponse;
import com.example.mathmatch.modules.auth.model.User;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/verifications")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin - Verificação de Tutores", description = "Fila de revisão e aprovação de certificados de tutores")
public class AdminVerificationController {

    private final AdminVerificationService service;

    @GetMapping
    @Operation(summary = "Fila de verificações pendentes", description = "Lista paginada de tutores aguardando revisão.")
    public ResponseEntity<PageResponse<VerificationQueueResponse>> getPendingQueue(
            @ParameterObject Pageable pageable
    ) {
        return ResponseEntity.ok(PageResponse.of(service.getPendingVerifications(pageable)));
    }

    @GetMapping("/{tutorId}")
    @Operation(summary = "Detalhe do tutor", description = "Retorna perfil, certificados e histórico de revisões do tutor.")
    public ResponseEntity<VerificationDetailResponse> getTutorDetail(@PathVariable UUID tutorId) {
        return ResponseEntity.ok(service.getTutorVerificationDetail(tutorId));
    }

    @PostMapping("/{tutorId}/approve")
    @Operation(summary = "Aprovar tutor", description = "Aprova o tutor, tornando-o visível nas buscas.")
    public ResponseEntity<Void> approve(
            @PathVariable UUID tutorId,
            @AuthenticationPrincipal User admin,
            @RequestBody(required = false) @Valid ReviewActionRequest request
    ) {
        service.approve(tutorId, admin.getId(), request);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{tutorId}/reject")
    @Operation(summary = "Rejeitar tutor", description = "Rejeita os documentos do tutor. Requer motivo.")
    public ResponseEntity<Void> reject(
            @PathVariable UUID tutorId,
            @AuthenticationPrincipal User admin,
            @RequestBody @Valid ReviewActionRequest request
    ) {
        service.reject(tutorId, admin.getId(), request);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{tutorId}/request-resubmission")
    @Operation(summary = "Solicitar reenvio", description = "Solicita que o tutor corrija e reenvie documentos. Requer notas.")
    public ResponseEntity<Void> requestResubmission(
            @PathVariable UUID tutorId,
            @AuthenticationPrincipal User admin,
            @RequestBody @Valid ReviewActionRequest request
    ) {
        service.requestResubmission(tutorId, admin.getId(), request);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{tutorId}/history")
    @Operation(summary = "Histórico de revisões", description = "Retorna o histórico de ações administrativas para o tutor.")
    public ResponseEntity<List<ReviewHistoryResponse>> getHistory(@PathVariable UUID tutorId) {
        return ResponseEntity.ok(service.getReviewHistory(tutorId));
    }
}
