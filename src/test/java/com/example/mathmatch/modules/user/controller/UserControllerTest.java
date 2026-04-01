package com.example.mathmatch.modules.user.controller;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.user.dto.UpdateUserRequestDTO;
import com.example.mathmatch.modules.user.dto.UserResponseDTO;
import com.example.mathmatch.modules.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserControllerTest {

    @Test
    void getMe_shouldReturn200() {
        UserService service = mock(UserService.class);
        UserController controller = new UserController(service);

        User u = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("u@test.com").password("x").name("U").active(true).build();
        when(service.getUserProfile(eq(u.getId()))).thenReturn(
                new UserResponseDTO(u.getId(), "U", "u@test.com", Role.STUDENT, null, null, null)
        );

        var entity = controller.getMyProfile(u);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void putMe_shouldReturn200() {
        UserService service = mock(UserService.class);
        UserController controller = new UserController(service);

        User u = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("u@test.com").password("x").name("U").active(true).build();
        when(service.updateMyProfile(eq(u.getId()), any(UpdateUserRequestDTO.class))).thenReturn(
                new UserResponseDTO(u.getId(), "New", "u@test.com", Role.STUDENT, null, "11999999999", null)
        );

        var entity = controller.updateMyProfile(u, new UpdateUserRequestDTO("New", "11999999999"));
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}

