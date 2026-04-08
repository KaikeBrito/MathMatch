package com.example.mathmatch.modules.tutor.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.mathmatch.config.security.RateLimit;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.tutor.dto.CertificateResponse;
import com.example.mathmatch.modules.tutor.dto.CertificateUploadRequest;
import com.example.mathmatch.modules.tutor.service.TutorCertificateService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/tutors/me/certificates")
@RequiredArgsConstructor
@PreAuthorize("hasRole('TUTOR')")
@Tag(name = "Tutor Certificates", description = "Upload e gerenciamento de certificados para verificação de tutores")
public class TutorCertificateController {

    private final TutorCertificateService service;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RateLimit(requests = 10, windowInSeconds = 3600)
    @Operation(summary = "Upload de certificado", description = "Envia um certificado (PDF/imagem) com metadados para verificação.")
    public ResponseEntity<CertificateResponse> upload(
            @AuthenticationPrincipal User user,
            @RequestParam("type") String type,
            @RequestParam("title") String title,
            @RequestParam(value = "institution", required = false) String institution,
            @RequestParam("file") MultipartFile file
    ) {
        var request = new CertificateUploadRequest(type, title, institution);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.uploadCertificate(user.getId(), request, file));
    }

    @GetMapping
    @Operation(summary = "Listar certificados", description = "Retorna todos os certificados do tutor autenticado.")
    public ResponseEntity<List<CertificateResponse>> list(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(service.listCertificates(user.getId()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remover certificado", description = "Remove um certificado. Não permitido durante revisão.")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal User user,
            @PathVariable UUID id
    ) {
        service.deleteCertificate(user.getId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/submit")
    @RateLimit(requests = 3, windowInSeconds = 3600)
    @Operation(summary = "Submeter para revisão", description = "Envia os certificados para revisão administrativa. Requer pelo menos 1 certificado.")
    public ResponseEntity<Void> submitForReview(@AuthenticationPrincipal User user) {
        service.submitForReview(user.getId());
        return ResponseEntity.ok().build();
    }
}
