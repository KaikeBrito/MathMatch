package com.example.mathmatch.modules.tutor.service;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.files.FileStorageService;
import com.example.mathmatch.modules.tutor.dto.CertificateResponse;
import com.example.mathmatch.modules.tutor.dto.CertificateUploadRequest;
import com.example.mathmatch.modules.tutor.model.CertificateType;
import com.example.mathmatch.modules.tutor.model.TutorCertificate;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.model.VerificationStatus;
import com.example.mathmatch.modules.tutor.repository.TutorCertificateRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class TutorCertificateService {

    private final TutorCertificateRepository certificateRepository;
    private final TutorProfileRepository tutorProfileRepository;
    private final FileStorageService fileStorageService;

    private static final int MAX_CERTIFICATES = 5;

    @Transactional
    public CertificateResponse uploadCertificate(UUID userId, CertificateUploadRequest request, MultipartFile file) {
        TutorProfile profile = tutorProfileRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Perfil de tutor não encontrado"));

        if (certificateRepository.countByTutorId(userId) >= MAX_CERTIFICATES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Limite máximo de " + MAX_CERTIFICATES + " certificados atingido.");
        }

        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O arquivo não pode estar vazio.");
        }

        CertificateType type = parseCertificateType(request.type());

        String fileUrl = fileStorageService.storeFile(file, "cert");

        TutorCertificate certificate = TutorCertificate.builder()
                .tutor(profile)
                .type(type)
                .title(request.title())
                .institution(request.institution())
                .fileUrl(fileUrl)
                .originalFileName(file.getOriginalFilename())
                .build();

        TutorCertificate saved = certificateRepository.save(certificate);
        log.info("Certificado {} salvo para tutor {}", saved.getId(), userId);

        if (profile.getVerificationStatus() == VerificationStatus.REJECTED) {
            profile.setVerificationStatus(VerificationStatus.PENDING_DOCUMENTS);
            tutorProfileRepository.save(profile);
        }

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CertificateResponse> listCertificates(UUID userId) {
        return certificateRepository.findAllByTutorIdOrderByUploadedAtDesc(userId)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public void deleteCertificate(UUID userId, UUID certificateId) {
        TutorProfile profile = tutorProfileRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Perfil de tutor não encontrado"));

        if (profile.getVerificationStatus() == VerificationStatus.UNDER_REVIEW) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Não é possível remover certificados durante a revisão.");
        }

        TutorCertificate certificate = certificateRepository.findById(certificateId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Certificado não encontrado"));

        if (!certificate.getTutor().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Certificado não pertence a este tutor.");
        }

        fileStorageService.deleteFile(certificate.getFileUrl());
        certificateRepository.delete(certificate);
        log.info("Certificado {} removido pelo tutor {}", certificateId, userId);
    }

    @Transactional
    @CacheEvict(value = "tutors", key = "#userId")
    public void submitForReview(UUID userId) {
        TutorProfile profile = tutorProfileRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Perfil de tutor não encontrado"));

        VerificationStatus current = profile.getVerificationStatus();
        if (current != VerificationStatus.PENDING_DOCUMENTS && current != VerificationStatus.RESUBMISSION_REQUESTED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Só é possível submeter para revisão nos estados PENDING_DOCUMENTS ou RESUBMISSION_REQUESTED. Status atual: " + current);
        }

        long certCount = certificateRepository.countByTutorId(userId);
        if (certCount == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "É necessário enviar pelo menos 1 certificado antes de submeter para revisão.");
        }

        profile.setVerificationStatus(VerificationStatus.UNDER_REVIEW);
        tutorProfileRepository.save(profile);
        log.info("Tutor {} submeteu perfil para revisão com {} certificado(s)", userId, certCount);
    }

    private CertificateType parseCertificateType(String type) {
        try {
            return CertificateType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Tipo de certificado inválido: " + type + ". Valores aceitos: DIPLOMA, TEACHING_LICENSE, SPECIALIZATION, OTHER");
        }
    }

    private CertificateResponse mapToResponse(TutorCertificate cert) {
        return CertificateResponse.builder()
                .id(cert.getId())
                .type(cert.getType().name())
                .title(cert.getTitle())
                .institution(cert.getInstitution())
                .fileUrl(cert.getFileUrl())
                .originalFileName(cert.getOriginalFileName())
                .uploadedAt(cert.getUploadedAt())
                .build();
    }
}
