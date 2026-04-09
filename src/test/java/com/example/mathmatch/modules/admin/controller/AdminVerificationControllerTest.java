package com.example.mathmatch.modules.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import com.example.mathmatch.modules.admin.dto.ReviewActionRequest;
import com.example.mathmatch.modules.admin.dto.VerificationDetailResponse;
import com.example.mathmatch.modules.admin.dto.VerificationQueueResponse;
import com.example.mathmatch.modules.admin.service.AdminVerificationService;
import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.shared.dto.PageResponse;

class AdminVerificationControllerTest {

    @Test
    void getPendingQueue_delegatesToService() {
        AdminVerificationService service = org.mockito.Mockito.mock(AdminVerificationService.class);
        AdminVerificationController controller = new AdminVerificationController(service);
        Pageable pageable = PageRequest.of(0, 5);
        Page<VerificationQueueResponse> page = new PageImpl<>(List.of());
        when(service.getPendingVerifications(pageable)).thenReturn(page);

        var response = controller.getPendingQueue(pageable);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(PageResponse.of(page));
    }

    @Test
    void getTutorDetail_delegatesToService() {
        AdminVerificationService service = org.mockito.Mockito.mock(AdminVerificationService.class);
        AdminVerificationController controller = new AdminVerificationController(service);
        UUID tutorId = UUID.randomUUID();
        VerificationDetailResponse dto = VerificationDetailResponse.builder()
                .tutorId(tutorId)
                .tutorName("X")
                .tutorEmail("x@x.com")
                .bio("b")
                .verificationStatus("UNDER_REVIEW")
                .photoUrl(null)
                .certificates(List.of())
                .reviewHistory(List.of())
                .build();
        when(service.getTutorVerificationDetail(tutorId)).thenReturn(dto);

        var response = controller.getTutorDetail(tutorId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isSameAs(dto);
    }

    @Test
    void approve_delegatesWithAdminId() {
        AdminVerificationService service = org.mockito.Mockito.mock(AdminVerificationService.class);
        AdminVerificationController controller = new AdminVerificationController(service);
        UUID tutorId = UUID.randomUUID();
        User admin = User.builder().id(UUID.randomUUID()).role(Role.ADMIN).email("a@test.com").password("x").name("A").active(true).build();
        ReviewActionRequest body = new ReviewActionRequest("ok");

        var response = controller.approve(tutorId, admin, body);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(service).approve(eq(tutorId), eq(admin.getId()), eq(body));
    }

    @Test
    void reject_and_resubmission_delegate() {
        AdminVerificationService service = org.mockito.Mockito.mock(AdminVerificationService.class);
        AdminVerificationController controller = new AdminVerificationController(service);
        UUID tutorId = UUID.randomUUID();
        User admin = User.builder().id(UUID.randomUUID()).role(Role.ADMIN).email("a@test.com").password("x").name("A").active(true).build();
        ReviewActionRequest body = new ReviewActionRequest("motivo");

        assertThat(controller.reject(tutorId, admin, body).getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(service).reject(eq(tutorId), eq(admin.getId()), any(ReviewActionRequest.class));

        assertThat(controller.requestResubmission(tutorId, admin, body).getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(service).requestResubmission(eq(tutorId), eq(admin.getId()), any(ReviewActionRequest.class));
    }

    @Test
    void getHistory_delegates() {
        AdminVerificationService service = org.mockito.Mockito.mock(AdminVerificationService.class);
        AdminVerificationController controller = new AdminVerificationController(service);
        UUID tutorId = UUID.randomUUID();
        when(service.getReviewHistory(tutorId)).thenReturn(List.of());

        var response = controller.getHistory(tutorId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEmpty();
    }
}
