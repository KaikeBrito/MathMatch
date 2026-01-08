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
import com.example.mathmatch.modules.auth.dto.SignupRequest;
import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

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
        SignupRequest request = new SignupRequest("John Doe", "john@mail.com", "123456", Role.STUDENT);
        User savedUser = User.builder().id(UUID.randomUUID()).name("John Doe").email("john@mail.com").role(Role.STUDENT).build();

        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(passwordEncoder.encode(request.getPassword())).thenReturn("encodedPass");
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        when(jwtService.generateToken(savedUser)).thenReturn("jwt-token");

        AuthResponse response = authService.signup(request);

        assertNotNull(response);
        assertEquals("jwt-token", response.getToken());

        verify(valueOperations, times(1)).set(
            anyString(), 
            eq(savedUser.getId().toString()), 
            any(Duration.class)
        );
        
        verify(notificationService).sendAccountVerification(eq("john@mail.com"), anyString(), anyString());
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

        assertEquals("Email confirmado com sucesso! Você já pode aproveitar todos os recursos.", result);
        verify(userRepository).save(user); 
        verify(redisTemplate).delete(redisKey);
    }

    @Test
    @DisplayName("ConfirmToken: Deve falhar se token não existir no Redis (Expirado)")
    void shouldFailIfTokenNotFoundInRedis() {
        String token = "expired-token";
        when(valueOperations.get("auth:confirm:" + token)).thenReturn(null);

        assertThrows(IllegalStateException.class, () -> authService.confirmToken(token));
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
}