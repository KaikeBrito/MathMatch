package com.example.mathmatch.modules.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.mathmatch.modules.auth.dto.AuthResponse;
import com.example.mathmatch.modules.auth.dto.LoginRequest;
import com.example.mathmatch.modules.auth.dto.RefreshTokenRequest;
import com.example.mathmatch.modules.auth.dto.ResetPasswordRequestDTO;
import com.example.mathmatch.modules.auth.dto.SignupRequest;
import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import com.example.mathmatch.shared.exception.InvalidTokenException;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @InjectMocks
    private AuthService authService;

    @Mock private UserRepository userRepository;
    @Mock private TutorProfileRepository tutorProfileRepository;
    @Mock private NotificationService notificationService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private RedisTemplate<String, Object> redisTemplate;
    @Mock private ValueOperations<String, Object> valueOperations;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "apiBaseUrl", "http://localhost:8080");
        ReflectionTestUtils.setField(authService, "frontendBaseUrl", "http://localhost:3000");

        org.mockito.Mockito.lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    @DisplayName("Signup: Deve salvar usuário, salvar token no Redis e enviar email")
    void shouldRegisterUserSuccessfully() {
        SignupRequest request = new SignupRequest("John Doe", "john@mail.com", "Calado123!", Role.STUDENT, "12345678900", "11999999999", LocalDate.of(2000, 1, 1));
        User savedUser = User.builder().id(UUID.randomUUID()).name("John Doe").email("john@mail.com").role(Role.STUDENT).build();

        when(userRepository.existsByEmail(request.email())).thenReturn(false);
        when(passwordEncoder.encode(request.password())).thenReturn("encodedPass");
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        
        when(jwtService.generateToken(savedUser)).thenReturn("access-token");
        when(jwtService.generateRefreshToken(savedUser)).thenReturn("refresh-token");

        AuthResponse response = authService.signup(request);

        assertNotNull(response);
        assertEquals("access-token", response.accessToken());
        assertEquals("refresh-token", response.refreshToken());

        verify(valueOperations, times(1)).set(
            anyString(), 
            eq(savedUser.getId().toString()), 
            any(Duration.class)
        );
        
        verify(notificationService).sendAccountVerification(eq("john@mail.com"), anyString(), anyString());
    }

    @Test
    @DisplayName("Login: Deve autenticar e retornar tokens")
    void shouldLoginSuccessfully() {
        LoginRequest request = new LoginRequest("john@mail.com", "password");
        User user = User.builder().id(UUID.randomUUID()).email("john@mail.com").role(Role.STUDENT).name("John").build();

        when(userRepository.findByEmail(request.email())).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("access-token");
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");

        AuthResponse response = authService.login(request);

        assertNotNull(response);
        assertEquals("access-token", response.accessToken());
        verify(authenticationManager).authenticate(any());
    }

    @Test
    @DisplayName("RefreshToken: Deve gerar novo access token se refresh for válido")
    void shouldRefreshTokenSuccessfully() {
        RefreshTokenRequest request = new RefreshTokenRequest("valid-refresh-token");
        User user = User.builder().id(UUID.randomUUID()).email("john@mail.com").role(Role.STUDENT).name("John").build();

        when(jwtService.extractUsername(request.refreshToken())).thenReturn("john@mail.com");
        when(userRepository.findByEmail("john@mail.com")).thenReturn(Optional.of(user));
        when(jwtService.isTokenValid(request.refreshToken(), user)).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("new-access-token");

        AuthResponse response = authService.refreshToken(request);

        assertEquals("new-access-token", response.accessToken());
        assertEquals("valid-refresh-token", response.refreshToken());
    }

    @Test
    @DisplayName("ConfirmToken: Deve ativar usuário se token existir no Redis")
    void shouldConfirmTokenSuccessfully() {
        String token = "valid-uuid-token";
        String redisKey = "auth:confirm:" + token;
        UUID userId = UUID.randomUUID();
        User user = User.builder().id(userId).email("john@mail.com").isEmailVerified(false).build();

        when(valueOperations.get(redisKey)).thenReturn(userId.toString());
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        String result = authService.confirmToken(token);

        assertEquals("Email confirmado com sucesso! Sua conta está ativa.", result);
        verify(userRepository).save(user); 
        verify(redisTemplate).delete(redisKey);
    }

    @Test
    @DisplayName("ConfirmToken: Deve falhar se token não existir no Redis (Expirado)")
    void shouldFailIfTokenNotFoundInRedis() {
        String token = "expired-token";
        when(valueOperations.get("auth:confirm:" + token)).thenReturn(null);

        assertThrows(IllegalArgumentException.class, () -> authService.confirmToken(token));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("ForgotPassword: Deve gerar token no Redis e enviar email")
    void shouldHandleForgotPassword() {
        String email = "john@mail.com";
        User user = User.builder().id(UUID.randomUUID()).email(email).name("John Doe").build();
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));

        authService.forgotPassword(email);

        verify(valueOperations).set(
            anyString(), 
            eq(user.getId().toString()), 
            eq(Duration.ofMinutes(30))
        );
        verify(notificationService).sendPasswordReset(eq(email), anyString(), anyString());
    }

    @Test
    @DisplayName("ResetPassword: Deve atualizar senha e remover token do Redis")
    void shouldResetPasswordSuccessfully() {
        String token = "reset-uuid";
        String redisKey = "auth:reset:" + token;
        UUID userId = UUID.randomUUID();
        User user = User.builder().id(userId).email("john@mail.com").password("old").build();
        var request = new ResetPasswordRequestDTO(token, "NovaSenha1!");

        when(valueOperations.get(redisKey)).thenReturn(userId.toString());
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("NovaSenha1!")).thenReturn("encoded-new");

        authService.resetPassword(request);

        verify(userRepository).save(user);
        assertEquals("encoded-new", user.getPassword());
        verify(redisTemplate).delete(redisKey);
    }

    @Test
    @DisplayName("ResetPassword: Deve lançar InvalidTokenException se token não existir no Redis")
    void shouldFailResetPasswordWhenTokenMissing() {
        var request = new ResetPasswordRequestDTO("bad", "NovaSenha1!");
        when(valueOperations.get("auth:reset:bad")).thenReturn(null);

        assertThrows(InvalidTokenException.class, () -> authService.resetPassword(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Signup: Deve rejeitar cadastro com Role.ADMIN")
    void shouldRejectAdminSignup() {
        SignupRequest request = new SignupRequest("Admin", "admin@mail.com", "Calado123!", Role.ADMIN, "00011122233", "11999999999", LocalDate.of(1990, 1, 1));

        assertThrows(IllegalArgumentException.class, () -> authService.signup(request));
        verify(userRepository, never()).save(any());
    }
}