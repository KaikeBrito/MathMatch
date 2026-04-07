package com.example.mathmatch.modules.auth.controller;

import com.example.mathmatch.modules.auth.dto.AuthResponse;
import com.example.mathmatch.modules.auth.dto.LoginRequest;
import com.example.mathmatch.modules.auth.dto.RefreshTokenRequest;
import com.example.mathmatch.modules.auth.dto.ResetPasswordRequestDTO;
import com.example.mathmatch.modules.auth.dto.SignupRequest;
import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthControllerTest {

    @Test
    void signup_shouldReturn201() {
        AuthService service = mock(AuthService.class);
        AuthController controller = new AuthController(service);

        AuthResponse response = AuthResponse.builder()
                .accessToken("access")
                .refreshToken("refresh")
                .userId(UUID.randomUUID())
                .name("John")
                .role("STUDENT")
                .build();
        when(service.signup(any(SignupRequest.class))).thenReturn(response);

        SignupRequest request = SignupRequest.builder()
                .name("John")
                .email("john@test.com")
                .password("123456")
                .role(Role.STUDENT)
                .cpf("12345678901")
                .phone("11999999999")
                .birthDate(LocalDate.of(2000, 1, 1))
                .build();

        var entity = controller.signup(request);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(entity.getBody()).isEqualTo(response);
    }

    @Test
    void login_shouldReturn200() {
        AuthService service = mock(AuthService.class);
        AuthController controller = new AuthController(service);

        AuthResponse response = AuthResponse.builder()
                .accessToken("access")
                .refreshToken("refresh")
                .userId(UUID.randomUUID())
                .name("John")
                .role("STUDENT")
                .build();
        when(service.login(any(LoginRequest.class))).thenReturn(response);

        var entity = controller.login(LoginRequest.builder().email("john@test.com").password("123456").build());
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(entity.getBody()).isEqualTo(response);
    }

    @Test
    void refresh_shouldReturn200() {
        AuthService service = mock(AuthService.class);
        AuthController controller = new AuthController(service);

        AuthResponse response = AuthResponse.builder()
                .accessToken("new-access")
                .refreshToken("same-refresh")
                .userId(UUID.randomUUID())
                .name("John")
                .role("STUDENT")
                .build();
        when(service.refreshToken(any(RefreshTokenRequest.class))).thenReturn(response);

        var entity = controller.refresh(new RefreshTokenRequest("same-refresh"));
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(entity.getBody()).isEqualTo(response);
        verify(service).refreshToken(any(RefreshTokenRequest.class));
    }

    @Test
    void forgotPassword_shouldCallService_andReturn200() {
        AuthService service = mock(AuthService.class);
        AuthController controller = new AuthController(service);
        doNothing().when(service).forgotPassword(eq("john@test.com"));

        var entity = controller.forgotPassword(Map.of("email", "john@test.com"));
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(entity.getBody()).containsKey("message");
        verify(service).forgotPassword("john@test.com");
    }

    @Test
    void resetPassword_shouldCallService_andReturn200() {
        AuthService service = mock(AuthService.class);
        AuthController controller = new AuthController(service);
        doNothing().when(service).resetPassword(any(ResetPasswordRequestDTO.class));

        var entity = controller.resetPassword(ResetPasswordRequestDTO.builder().token("t").newPassword("123456").build());
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(entity.getBody()).isEqualTo(Map.of("message", "Senha redefinida com sucesso"));
    }

    @Test
    void confirm_shouldReturnJsonMap() {
        AuthService service = mock(AuthService.class);
        AuthController controller = new AuthController(service);
        when(service.confirmToken("abc")).thenReturn("Email confirmado com sucesso! Sua conta está ativa.");

        var entity = controller.confirm("abc");
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(entity.getBody()).containsEntry("message", "Email confirmado com sucesso! Sua conta está ativa.");
        verify(service).confirmToken("abc");
    }
}

