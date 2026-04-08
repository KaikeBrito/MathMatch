package com.example.mathmatch.modules.admin.service;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.admin.dto.ReviewActionRequest;
import com.example.mathmatch.modules.admin.dto.ReviewHistoryResponse;
import com.example.mathmatch.modules.admin.dto.VerificationDetailResponse;
import com.example.mathmatch.modules.admin.dto.VerificationQueueResponse;
import com.example.mathmatch.modules.admin.model.VerificationReview;
import com.example.mathmatch.modules.admin.repository.VerificationReviewRepository;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.tutor.dto.CertificateResponse;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.model.VerificationStatus;
import com.example.mathmatch.modules.tutor.repository.TutorCertificateRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminVerificationService {

    private final TutorProfileRepository tutorProfileRepository;
    private final TutorCertificateRepository certificateRepository;
    private final VerificationReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Transactional(readOnly = true)
    public Page<VerificationQueueResponse> getPendingVerifications(Pageable pageable) {
        return tutorProfileRepository.findByVerificationStatus(VerificationStatus.UNDER_REVIEW, pageable)
                .map(this::mapToQueueResponse);
    }

    @Transactional(readOnly = true)
    public VerificationDetailResponse getTutorVerificationDetail(UUID tutorId) {
        TutorProfile profile = tutorProfileRepository.findById(tutorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tutor não encontrado"));

        List<CertificateResponse> certificates = certificateRepository
                .findAllByTutorIdOrderByUploadedAtDesc(tutorId)
                .stream()
                .map(cert -> CertificateResponse.builder()
                        .id(cert.getId())
                        .type(cert.getType().name())
                        .title(cert.getTitle())
                        .institution(cert.getInstitution())
                        .fileUrl(cert.getFileUrl())
                        .originalFileName(cert.getOriginalFileName())
                        .uploadedAt(cert.getUploadedAt())
                        .build())
                .collect(Collectors.toList());

        List<ReviewHistoryResponse> history = reviewRepository
                .findAllByTutorIdOrderByReviewedAtDesc(tutorId)
                .stream()
                .map(this::mapToHistoryResponse)
                .collect(Collectors.toList());

        return VerificationDetailResponse.builder()
                .tutorId(profile.getId())
                .tutorName(profile.getUser().getName())
                .tutorEmail(profile.getUser().getEmail())
                .bio(profile.getBio())
                .verificationStatus(profile.getVerificationStatus().name())
                .photoUrl(profile.getPhotoUrl())
                .certificates(certificates)
                .reviewHistory(history)
                .build();
    }

    @Transactional
    @CacheEvict(value = "tutors", key = "#tutorId")
    public void approve(UUID tutorId, UUID reviewerId, ReviewActionRequest request) {
        TutorProfile profile = getProfileForReview(tutorId);

        VerificationStatus previous = profile.getVerificationStatus();
        profile.setVerificationStatus(VerificationStatus.APPROVED);
        tutorProfileRepository.save(profile);

        saveReview(tutorId, reviewerId, previous, VerificationStatus.APPROVED, request != null ? request.notes() : null);

        notificationService.sendVerificationApproved(profile.getUser().getEmail(), profile.getUser().getName());
        log.info("Tutor {} aprovado pelo admin {}", tutorId, reviewerId);
    }

    @Transactional
    @CacheEvict(value = "tutors", key = "#tutorId")
    public void reject(UUID tutorId, UUID reviewerId, ReviewActionRequest request) {
        if (request == null || request.notes() == null || request.notes().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "É obrigatório informar o motivo da rejeição.");
        }

        TutorProfile profile = getProfileForReview(tutorId);

        VerificationStatus previous = profile.getVerificationStatus();
        profile.setVerificationStatus(VerificationStatus.REJECTED);
        tutorProfileRepository.save(profile);

        saveReview(tutorId, reviewerId, previous, VerificationStatus.REJECTED, request.notes());

        notificationService.sendVerificationRejected(profile.getUser().getEmail(), profile.getUser().getName(), request.notes());
        log.info("Tutor {} rejeitado pelo admin {}. Motivo: {}", tutorId, reviewerId, request.notes());
    }

    @Transactional
    @CacheEvict(value = "tutors", key = "#tutorId")
    public void requestResubmission(UUID tutorId, UUID reviewerId, ReviewActionRequest request) {
        if (request == null || request.notes() == null || request.notes().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "É obrigatório informar o que precisa ser corrigido.");
        }

        TutorProfile profile = getProfileForReview(tutorId);

        VerificationStatus previous = profile.getVerificationStatus();
        profile.setVerificationStatus(VerificationStatus.RESUBMISSION_REQUESTED);
        tutorProfileRepository.save(profile);

        saveReview(tutorId, reviewerId, previous, VerificationStatus.RESUBMISSION_REQUESTED, request.notes());

        notificationService.sendVerificationResubmission(profile.getUser().getEmail(), profile.getUser().getName(), request.notes());
        log.info("Tutor {} - resubmissão solicitada pelo admin {}", tutorId, reviewerId);
    }

    @Transactional(readOnly = true)
    public List<ReviewHistoryResponse> getReviewHistory(UUID tutorId) {
        tutorProfileRepository.findById(tutorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tutor não encontrado"));

        return reviewRepository.findAllByTutorIdOrderByReviewedAtDesc(tutorId)
                .stream()
                .map(this::mapToHistoryResponse)
                .collect(Collectors.toList());
    }

    private TutorProfile getProfileForReview(UUID tutorId) {
        TutorProfile profile = tutorProfileRepository.findById(tutorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tutor não encontrado"));

        if (profile.getVerificationStatus() != VerificationStatus.UNDER_REVIEW) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Só é possível revisar tutores no estado UNDER_REVIEW. Status atual: " + profile.getVerificationStatus());
        }

        return profile;
    }

    private void saveReview(UUID tutorId, UUID reviewerId, VerificationStatus previous, VerificationStatus newStatus, String notes) {
        User reviewer = userRepository.findById(reviewerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Revisor não encontrado"));

        TutorProfile tutor = tutorProfileRepository.getReferenceById(tutorId);

        VerificationReview review = VerificationReview.builder()
                .tutor(tutor)
                .reviewer(reviewer)
                .previousStatus(previous)
                .newStatus(newStatus)
                .notes(notes)
                .build();

        reviewRepository.save(review);
    }

    private VerificationQueueResponse mapToQueueResponse(TutorProfile profile) {
        return VerificationQueueResponse.builder()
                .tutorId(profile.getId())
                .tutorName(profile.getUser().getName())
                .tutorEmail(profile.getUser().getEmail())
                .verificationStatus(profile.getVerificationStatus().name())
                .certificateCount(profile.getCertificates() != null ? profile.getCertificates().size() : 0)
                .photoUrl(profile.getPhotoUrl())
                .build();
    }

    private ReviewHistoryResponse mapToHistoryResponse(VerificationReview review) {
        return ReviewHistoryResponse.builder()
                .id(review.getId())
                .reviewerName(review.getReviewer().getName())
                .previousStatus(review.getPreviousStatus().name())
                .newStatus(review.getNewStatus().name())
                .notes(review.getNotes())
                .reviewedAt(review.getReviewedAt())
                .build();
    }
}
