package com.example.mathmatch.modules.tutor.controller;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.tutor.dto.TutorResponse;
import com.example.mathmatch.modules.tutor.service.TutorService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TutorControllerTest {

    @Test
    void featured_shouldClampLimitTo12() {
        TutorService service = mock(TutorService.class);
        TutorController controller = new TutorController(service);

        when(service.getFeaturedTutors(any(Pageable.class))).thenReturn(List.of());

        var entity = controller.featured(50);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(service).getFeaturedTutors(captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(12);
    }

    @Test
    void getMyProfile_shouldReturn200() {
        TutorService service = mock(TutorService.class);
        TutorController controller = new TutorController(service);

        User tutor = User.builder().id(UUID.randomUUID()).role(Role.TUTOR).email("t@test.com").password("x").name("T").active(true).build();
        when(service.getProfile(eq(tutor.getId()))).thenReturn(TutorResponse.builder().id(tutor.getId()).build());

        var entity = controller.getMyProfile(tutor);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}

