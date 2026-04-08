package com.example.mathmatch.modules.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.admin.dto.ReviewActionRequest;
import com.example.mathmatch.modules.admin.dto.VerificationDetailResponse;
import com.example.mathmatch.modules.admin.model.VerificationReview;
import com.example.mathmatch.modules.admin.repository.VerificationReviewRepository;
import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.tutor.model.CertificateType;
import com.example.mathmatch.modules.tutor.model.TutorCertificate;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.model.VerificationStatus;
import com.example.mathmatch.modules.tutor.repository.TutorCertificateRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

@ExtendWith(MockitoExtension.class)
class AdminVerificationServiceTest {

    @Mock private TutorProfileRepository tutorProfileRepository;
    @Mock private TutorCertificateRepository certificateRepository;
    @Mock private VerificationReviewRepository reviewRepository;
    @Mock private UserRepository userRepository;
    @Mock private NotificationService notificationService;

    @InjectMocks
    private AdminVerificationService service;

    private UUID tutorId;
    private UUID reviewerId;
    private User tutorUser;
    private User reviewerUser;
    private TutorProfile underReviewProfile;

    @BeforeEach
    void setUp() {
        tutorId = UUID.randomUUID();
        reviewerId = UUID.randomUUID();
        tutorUser = User.builder().id(tutorId).name("Tutor A").email("t@math.com").password("x").role(Role.TUTOR).active(true).build();
        reviewerUser = User.builder().id(reviewerId).name("Admin").email("a@math.com").password("x").role(Role.ADMIN).active(true).build();

        underReviewProfile = TutorProfile.builder()
                .id(tutorId)
                .user(tutorUser)
                .bio("Bio")
                .photoUrl("https://photo")
                .verificationStatus(VerificationStatus.UNDER_REVIEW)
                .certificates(new java.util.ArrayList<>())
                .build();
    }

    @Test
    @DisplayName("getPendingVerifications retorna página mapeada")
    void getPendingVerifications_mapsProfiles() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<TutorProfile> page = new PageImpl<>(List.of(underReviewProfile));
        when(tutorProfileRepository.findByVerificationStatus(eq(VerificationStatus.UNDER_REVIEW), eq(pageable)))
                .thenReturn(page);

        var result = service.getPendingVerifications(pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).tutorId()).isEqualTo(tutorId);
        assertThat(result.getContent().get(0).verificationStatus()).isEqualTo("UNDER_REVIEW");
    }

    @Test
    @DisplayName("getTutorVerificationDetail monta certificados e histórico")
    void getTutorVerificationDetail_success() {
        TutorCertificate cert = TutorCertificate.builder()
                .id(UUID.randomUUID())
                .tutor(underReviewProfile)
                .type(CertificateType.DIPLOMA)
                .title("Math")
                .institution("Uni")
                .fileUrl("/f.cert")
                .originalFileName("a.pdf")
                .build();

        VerificationReview review = VerificationReview.builder()
                .id(UUID.randomUUID())
                .tutor(underReviewProfile)
                .reviewer(reviewerUser)
                .previousStatus(VerificationStatus.PENDING_DOCUMENTS)
                .newStatus(VerificationStatus.UNDER_REVIEW)
                .notes("ok")
                .build();

        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.of(underReviewProfile));
        when(certificateRepository.findAllByTutorIdOrderByUploadedAtDesc(tutorId)).thenReturn(List.of(cert));
        when(reviewRepository.findAllByTutorIdOrderByReviewedAtDesc(tutorId)).thenReturn(List.of(review));

        VerificationDetailResponse dto = service.getTutorVerificationDetail(tutorId);

        assertThat(dto.tutorId()).isEqualTo(tutorId);
        assertThat(dto.certificates()).hasSize(1);
        assertThat(dto.certificates().get(0).type()).isEqualTo("DIPLOMA");
        assertThat(dto.reviewHistory()).hasSize(1);
        assertThat(dto.reviewHistory().get(0).reviewerName()).isEqualTo("Admin");
    }

    @Test
    @DisplayName("getTutorVerificationDetail 404 se tutor não existe")
    void getTutorVerificationDetail_notFound() {
        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTutorVerificationDetail(tutorId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(HttpStatus.NOT_FOUND.value());
    }

    @Test
    @DisplayName("approve envia notificação e persiste review")
    void approve_success() {
        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.of(underReviewProfile));
        when(userRepository.findById(reviewerId)).thenReturn(Optional.of(reviewerUser));
        when(tutorProfileRepository.getReferenceById(tutorId)).thenReturn(underReviewProfile);
        when(reviewRepository.save(any(VerificationReview.class))).thenAnswer(i -> i.getArgument(0));

        service.approve(tutorId, reviewerId, new ReviewActionRequest("notas opcionais"));

        assertThat(underReviewProfile.getVerificationStatus()).isEqualTo(VerificationStatus.APPROVED);
        verify(tutorProfileRepository).save(underReviewProfile);
        verify(notificationService).sendVerificationApproved(tutorUser.getEmail(), tutorUser.getName());
    }

    @Test
    @DisplayName("reject exige motivo")
    void reject_requiresNotes() {
        assertThatThrownBy(() -> service.reject(tutorId, reviewerId, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(HttpStatus.BAD_REQUEST.value());

        assertThatThrownBy(() -> service.reject(tutorId, reviewerId, new ReviewActionRequest("  ")))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    @DisplayName("reject atualiza status e notifica")
    void reject_success() {
        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.of(underReviewProfile));
        when(userRepository.findById(reviewerId)).thenReturn(Optional.of(reviewerUser));
        when(tutorProfileRepository.getReferenceById(tutorId)).thenReturn(underReviewProfile);
        when(reviewRepository.save(any(VerificationReview.class))).thenAnswer(i -> i.getArgument(0));

        service.reject(tutorId, reviewerId, new ReviewActionRequest("documento ilegível"));

        assertThat(underReviewProfile.getVerificationStatus()).isEqualTo(VerificationStatus.REJECTED);
        verify(notificationService).sendVerificationRejected(
                tutorUser.getEmail(), tutorUser.getName(), "documento ilegível");
    }

    @Test
    @DisplayName("requestResubmission exige notas")
    void resubmission_requiresNotes() {
        assertThatThrownBy(() -> service.requestResubmission(tutorId, reviewerId, null))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    @DisplayName("requestResubmission altera status")
    void resubmission_success() {
        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.of(underReviewProfile));
        when(userRepository.findById(reviewerId)).thenReturn(Optional.of(reviewerUser));
        when(tutorProfileRepository.getReferenceById(tutorId)).thenReturn(underReviewProfile);
        when(reviewRepository.save(any(VerificationReview.class))).thenAnswer(i -> i.getArgument(0));

        service.requestResubmission(tutorId, reviewerId, new ReviewActionRequest("reenviar frente e verso"));

        assertThat(underReviewProfile.getVerificationStatus()).isEqualTo(VerificationStatus.RESUBMISSION_REQUESTED);
        verify(notificationService).sendVerificationResubmission(
                eq(tutorUser.getEmail()), eq(tutorUser.getName()), eq("reenviar frente e verso"));
    }

    @Test
    @DisplayName("getReviewHistory 404 se tutor inexistente")
    void getReviewHistory_notFound() {
        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getReviewHistory(tutorId))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    @DisplayName("getReviewHistory lista vazia")
    void getReviewHistory_empty() {
        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.of(underReviewProfile));
        when(reviewRepository.findAllByTutorIdOrderByReviewedAtDesc(tutorId)).thenReturn(Collections.emptyList());

        assertThat(service.getReviewHistory(tutorId)).isEmpty();
    }

    @Test
    @DisplayName("approve falha se tutor não está UNDER_REVIEW")
    void approve_wrongStatus() {
        underReviewProfile.setVerificationStatus(VerificationStatus.APPROVED);
        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.of(underReviewProfile));

        assertThatThrownBy(() -> service.approve(tutorId, reviewerId, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(HttpStatus.BAD_REQUEST.value());
    }
}
