package com.example.mathmatch.modules.tutor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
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
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.files.FileStorageService;
import com.example.mathmatch.modules.tutor.dto.CertificateUploadRequest;
import com.example.mathmatch.modules.tutor.model.CertificateType;
import com.example.mathmatch.modules.tutor.model.TutorCertificate;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.model.VerificationStatus;
import com.example.mathmatch.modules.tutor.repository.TutorCertificateRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

@ExtendWith(MockitoExtension.class)
class TutorCertificateServiceTest {

    @Mock private TutorCertificateRepository certificateRepository;
    @Mock private TutorProfileRepository tutorProfileRepository;
    @Mock private FileStorageService fileStorageService;

    @InjectMocks
    private TutorCertificateService service;

    private UUID userId;
    private User tutorUser;
    private TutorProfile profile;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        tutorUser = User.builder().id(userId).name("T").email("t@t.com").password("x").role(Role.TUTOR).active(true).build();
        profile = TutorProfile.builder()
                .id(userId)
                .user(tutorUser)
                .verificationStatus(VerificationStatus.PENDING_DOCUMENTS)
                .build();
    }

    @Test
    @DisplayName("uploadCertificate salva e retorna DTO")
    void upload_success() {
        CertificateUploadRequest req = new CertificateUploadRequest("DIPLOMA", "Title", "Inst");
        MultipartFile file = new MockMultipartFile("file", "doc.pdf", "application/pdf", new byte[] { 1, 2 });

        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(certificateRepository.countByTutorId(userId)).thenReturn(0L);
        when(fileStorageService.storeFile(file, "cert")).thenReturn("/stored/cert.pdf");
        when(certificateRepository.save(any(TutorCertificate.class))).thenAnswer(i -> {
            TutorCertificate c = i.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        var response = service.uploadCertificate(userId, req, file);

        assertThat(response.type()).isEqualTo("DIPLOMA");
        assertThat(response.title()).isEqualTo("Title");
        verify(certificateRepository).save(any(TutorCertificate.class));
    }

    @Test
    @DisplayName("uploadCertificate após REJECTED volta para PENDING_DOCUMENTS")
    void upload_afterRejected_resetsStatus() {
        profile.setVerificationStatus(VerificationStatus.REJECTED);
        CertificateUploadRequest req = new CertificateUploadRequest("OTHER", "T", null);
        MultipartFile file = new MockMultipartFile("f", "a.pdf", "application/pdf", new byte[] { 1 });

        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(certificateRepository.countByTutorId(userId)).thenReturn(0L);
        when(fileStorageService.storeFile(any(), eq("cert"))).thenReturn("/u");
        when(certificateRepository.save(any())).thenAnswer(i -> {
            TutorCertificate c = i.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        service.uploadCertificate(userId, req, file);

        assertThat(profile.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING_DOCUMENTS);
        verify(tutorProfileRepository).save(profile);
    }

    @Test
    @DisplayName("uploadCertificate bloqueia limite máximo")
    void upload_maxCertificates() {
        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(certificateRepository.countByTutorId(userId)).thenReturn(5L);

        assertThatThrownBy(() -> service.uploadCertificate(userId,
                new CertificateUploadRequest("DIPLOMA", "x", null),
                new MockMultipartFile("f", "a.pdf", "application/pdf", new byte[] { 1 })))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(HttpStatus.BAD_REQUEST.value());
    }

    @Test
    @DisplayName("uploadCertificate rejeita arquivo vazio")
    void upload_emptyFile() {
        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(certificateRepository.countByTutorId(userId)).thenReturn(0L);
        MultipartFile empty = new MockMultipartFile("f", "a.pdf", "application/pdf", new byte[0]);

        assertThatThrownBy(() -> service.uploadCertificate(userId,
                new CertificateUploadRequest("DIPLOMA", "x", null), empty))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    @DisplayName("uploadCertificate tipo inválido")
    void upload_invalidType() {
        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(certificateRepository.countByTutorId(userId)).thenReturn(0L);

        assertThatThrownBy(() -> service.uploadCertificate(userId,
                new CertificateUploadRequest("NOT_A_TYPE", "x", null),
                new MockMultipartFile("f", "a.pdf", "application/pdf", new byte[] { 1 })))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(HttpStatus.BAD_REQUEST.value());
    }

    @Test
    void listCertificates_mapsResults() {
        TutorCertificate cert = TutorCertificate.builder()
                .id(UUID.randomUUID())
                .tutor(profile)
                .type(CertificateType.SPECIALIZATION)
                .title("S")
                .fileUrl("/f")
                .build();
        when(certificateRepository.findAllByTutorIdOrderByUploadedAtDesc(userId)).thenReturn(List.of(cert));

        var listed = service.listCertificates(userId);
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).type()).isEqualTo("SPECIALIZATION");
    }

    @Test
    void deleteCertificate_blocksUnderReview() {
        profile.setVerificationStatus(VerificationStatus.UNDER_REVIEW);
        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));

        assertThatThrownBy(() -> service.deleteCertificate(userId, UUID.randomUUID()))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(HttpStatus.BAD_REQUEST.value());
    }

    @Test
    void deleteCertificate_forbiddenIfNotOwner() {
        UUID otherTutorId = UUID.randomUUID();
        TutorProfile other = TutorProfile.builder().id(otherTutorId).build();
        TutorCertificate cert = TutorCertificate.builder()
                .id(UUID.randomUUID())
                .tutor(other)
                .type(CertificateType.DIPLOMA)
                .title("t")
                .fileUrl("/x")
                .build();

        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(certificateRepository.findById(cert.getId())).thenReturn(Optional.of(cert));

        assertThatThrownBy(() -> service.deleteCertificate(userId, cert.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(HttpStatus.FORBIDDEN.value());
    }

    @Test
    void deleteCertificate_success() {
        TutorCertificate cert = TutorCertificate.builder()
                .id(UUID.randomUUID())
                .tutor(profile)
                .type(CertificateType.DIPLOMA)
                .title("t")
                .fileUrl("/files/x.pdf")
                .build();

        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(certificateRepository.findById(cert.getId())).thenReturn(Optional.of(cert));

        service.deleteCertificate(userId, cert.getId());

        verify(fileStorageService).deleteFile("/files/x.pdf");
        verify(certificateRepository).delete(cert);
    }

    @Test
    void submitForReview_wrongStatus() {
        profile.setVerificationStatus(VerificationStatus.APPROVED);
        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));

        assertThatThrownBy(() -> service.submitForReview(userId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(HttpStatus.BAD_REQUEST.value());
    }

    @Test
    void submitForReview_requiresAtLeastOneCert() {
        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(certificateRepository.countByTutorId(userId)).thenReturn(0L);

        assertThatThrownBy(() -> service.submitForReview(userId))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void submitForReview_successFromResubmission() {
        profile.setVerificationStatus(VerificationStatus.RESUBMISSION_REQUESTED);
        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));
        when(certificateRepository.countByTutorId(userId)).thenReturn(1L);

        service.submitForReview(userId);

        assertThat(profile.getVerificationStatus()).isEqualTo(VerificationStatus.UNDER_REVIEW);
        verify(tutorProfileRepository).save(profile);
    }

    @Test
    void upload_profileNotFound() {
        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.uploadCertificate(userId,
                new CertificateUploadRequest("DIPLOMA", "x", null),
                new MockMultipartFile("f", "a.pdf", "application/pdf", new byte[] { 1 })))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(HttpStatus.NOT_FOUND.value());
    }

    @Test
    void listCertificates_empty() {
        when(certificateRepository.findAllByTutorIdOrderByUploadedAtDesc(userId)).thenReturn(Collections.emptyList());
        assertThat(service.listCertificates(userId)).isEmpty();
    }

    @Test
    void deleteCertificate_certNotFound_doesNotCallStorageDelete() {
        when(tutorProfileRepository.findById(userId)).thenReturn(Optional.of(profile));
        UUID missingId = UUID.randomUUID();
        when(certificateRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteCertificate(userId, missingId))
                .isInstanceOf(ResponseStatusException.class);
        verify(fileStorageService, never()).deleteFile(any());
    }
}
