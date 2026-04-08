package com.example.mathmatch.modules.tutor.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.tutor.dto.CertificateResponse;
import com.example.mathmatch.modules.tutor.service.TutorCertificateService;

class TutorCertificateControllerTest {

    @Test
    void upload_delegatesAndReturns201() {
        TutorCertificateService service = org.mockito.Mockito.mock(TutorCertificateService.class);
        TutorCertificateController controller = new TutorCertificateController(service);
        User tutor = User.builder().id(UUID.randomUUID()).role(Role.TUTOR).email("t@test.com").password("x").name("T").active(true).build();
        MockMultipartFile file = new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[] { 1 });
        CertificateResponse dto = CertificateResponse.builder()
                .id(UUID.randomUUID())
                .type("DIPLOMA")
                .title("T")
                .institution("I")
                .fileUrl("/u")
                .originalFileName("a.pdf")
                .uploadedAt(null)
                .build();
        when(service.uploadCertificate(eq(tutor.getId()), any(), any())).thenReturn(dto);

        var response = controller.upload(tutor, "DIPLOMA", "T", "Inst", file);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isSameAs(dto);
    }

    @Test
    void list_delegates() {
        TutorCertificateService service = org.mockito.Mockito.mock(TutorCertificateService.class);
        TutorCertificateController controller = new TutorCertificateController(service);
        User tutor = User.builder().id(UUID.randomUUID()).role(Role.TUTOR).email("t@test.com").password("x").name("T").active(true).build();
        when(service.listCertificates(tutor.getId())).thenReturn(List.of());

        assertThat(controller.list(tutor).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void delete_delegates() {
        TutorCertificateService service = org.mockito.Mockito.mock(TutorCertificateService.class);
        TutorCertificateController controller = new TutorCertificateController(service);
        User tutor = User.builder().id(UUID.randomUUID()).role(Role.TUTOR).email("t@test.com").password("x").name("T").active(true).build();
        UUID certId = UUID.randomUUID();

        assertThat(controller.delete(tutor, certId).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(service).deleteCertificate(tutor.getId(), certId);
    }

    @Test
    void submitForReview_delegates() {
        TutorCertificateService service = org.mockito.Mockito.mock(TutorCertificateService.class);
        TutorCertificateController controller = new TutorCertificateController(service);
        User tutor = User.builder().id(UUID.randomUUID()).role(Role.TUTOR).email("t@test.com").password("x").name("T").active(true).build();

        assertThat(controller.submitForReview(tutor).getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(service).submitForReview(tutor.getId());
    }
}
