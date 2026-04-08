package com.example.mathmatch.modules.auth.service;

import com.example.mathmatch.modules.auth.dto.AuthResponse;
import com.example.mathmatch.modules.auth.dto.LoginRequest;
import com.example.mathmatch.modules.auth.dto.RefreshTokenRequest;
import com.example.mathmatch.modules.auth.dto.ResetPasswordRequestDTO;
import com.example.mathmatch.modules.auth.dto.SignupRequest;
import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.shared.exception.InvalidTokenException;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.model.VerificationStatus;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Serviço responsável por todo o ciclo de vida de Autenticação e Autorização.
 * Gerencia Cadastro, Login, Refresh Token, Recuperação de Senha e Validação de E-mail via Redis.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final TutorProfileRepository tutorProfileRepository;
    private final NotificationService notificationService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    
    private final RedisTemplate<String, Object> redisTemplate;

    @Value("${application.api.base-url}")
    private String apiBaseUrl;

    @Value("${application.frontend.base-url}")
    private String frontendBaseUrl;

    private static final String CONFIRM_PREFIX = "auth:confirm:";
    private static final String RESET_PREFIX = "auth:reset:";

    private static final String PASSWORD_PATTERN = "^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=!_])(?=\\S+$).{8,}$";
    private static final Pattern PATTERN = Pattern.compile(PASSWORD_PATTERN);

    /**
     * Realiza o cadastro de um novo usuário.
     * Gera Access Token e Refresh Token para login imediato (Optimistic Login).
     */
    @Transactional
    public AuthResponse signup(SignupRequest request) {

        if (request.role() == Role.ADMIN) {
            throw new IllegalArgumentException("Cadastro como administrador não é permitido via signup.");
        }

        if (userRepository.existsByEmail(request.email())) {
            throw new IllegalArgumentException("Email já cadastrado na plataforma."); 
        }

        if (userRepository.existsByCpf(request.cpf())) {
            throw new IllegalArgumentException("CPF já cadastrado na plataforma.");
        }
        
        validateStrongPassword(request.password());

        var user = User.builder()
                .name(request.name())
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))
                .role(request.role())
                .isEmailVerified(false)
                .cpf(request.cpf())
                .birthDate(request.birthDate())
                .phone(request.phone())
                .active(true)
                .build();

        var savedUser = userRepository.save(user);

        if (request.role() == Role.TUTOR) {
            TutorProfile profile = TutorProfile.builder()
                    .user(savedUser)
                    .verificationStatus(VerificationStatus.PENDING_DOCUMENTS)
                    .build();
            tutorProfileRepository.save(profile);
        }

        String tokenUuid = UUID.randomUUID().toString();
        String redisKey = CONFIRM_PREFIX + tokenUuid;
        
        redisTemplate.opsForValue().set(redisKey, savedUser.getId().toString(), Duration.ofHours(24));

        String link = apiBaseUrl + "/api/v1/auth/confirm?token=" + tokenUuid;
        notificationService.sendAccountVerification(savedUser.getEmail(), savedUser.getName(), link);
        
        log.info("📧 [AUTH] Signup realizado. Usuário ID: {}", savedUser.getId());
        
        var accessToken = jwtService.generateToken(savedUser);
        var refreshToken = jwtService.generateRefreshToken(savedUser);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .userId(savedUser.getId())
                .name(savedUser.getName())
                .role(savedUser.getRole().name())
                .build();
    }

    /**
     * Autentica as credenciais e retorna o par de Tokens (Access + Refresh).
     */
    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password())
        );

        var user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado."));
        
        var accessToken = jwtService.generateToken(user);
        var refreshToken = jwtService.generateRefreshToken(user);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .userId(user.getId())      
                .name(user.getName())    
                .role(user.getRole().name())
                .build();
    }

    /**
     * Renova o Access Token utilizando um Refresh Token válido.
     * Se o Refresh Token estiver expirado ou inválido, lança exceção forçando novo login.
     */
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        String requestRefreshToken = request.refreshToken();
        
        String userEmail = jwtService.extractUsername(requestRefreshToken);

        if (userEmail == null) {
             throw new IllegalArgumentException("Token inválido.");
        }

        var user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado."));

        if (!jwtService.isTokenValid(requestRefreshToken, user)) {
            throw new IllegalArgumentException("Refresh Token expirado ou inválido. Faça login novamente.");
        }

        String newAccessToken = jwtService.generateToken(user);

        return AuthResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(requestRefreshToken)
                .userId(user.getId())
                .name(user.getName())
                .role(user.getRole().name())
                .build();
    }

    /**
     * Valida o token clicado no e-mail e ativa a conta do usuário.
     */
    @Transactional
    public String confirmToken(String token) {
        String redisKey = CONFIRM_PREFIX + token;
        
        String userIdStr = (String) redisTemplate.opsForValue().get(redisKey);

        if (userIdStr == null) {
            throw new IllegalArgumentException("Link de confirmação inválido ou expirado.");
        }

        UUID userId = UUID.fromString(userIdStr);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Usuário vinculado ao token não encontrado."));

        if (user.isEmailVerified()) {
            redisTemplate.delete(redisKey);
            return "Email já foi confirmado anteriormente.";
        }

        user.setEmailVerified(true);
        userRepository.save(user);

        redisTemplate.delete(redisKey);

        return "Email confirmado com sucesso! Sua conta está ativa.";
    }

    /**
     * Inicia o fluxo de "Esqueci minha senha".
     */
    @Transactional
    public void forgotPassword(String email) {
        var userOptional = userRepository.findByEmail(email);
        
        if (userOptional.isEmpty()) {
            log.warn("Tentativa de reset de senha para email inexistente.");
            return; 
        }
        
        var user = userOptional.get();
        String token = UUID.randomUUID().toString();
        String redisKey = RESET_PREFIX + token;
        
        redisTemplate.opsForValue().set(redisKey, user.getId().toString(), Duration.ofMinutes(30));
        
        String link = frontendBaseUrl + "/reset-password?token=" + token;
        
        notificationService.sendPasswordReset(user.getEmail(), user.getName(), link);
        
        log.info("🔑 [RECUPERAÇÃO] Token de reset enviado para usuário ID: {}", user.getId());
    }

    /**
     * Finaliza o fluxo de recuperação: valida o token no Redis (mesmo prefixo de {@link #forgotPassword}),
     * aplica a política de senha forte, persiste o hash e remove o token de uso único.
     */
    @Transactional
    public void resetPassword(ResetPasswordRequestDTO request) {
        String redisKey = RESET_PREFIX + request.token();

        String userIdStr = (String) redisTemplate.opsForValue().get(redisKey);

        if (userIdStr == null) {
            throw new InvalidTokenException("Link de recuperação expirado ou inválido.");
        }

        validateStrongPassword(request.newPassword());

        UUID userId = UUID.fromString(userIdStr);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Usuário vinculado ao token não encontrado."));

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        redisTemplate.delete(redisKey);

        log.info("✅ Senha alterada com sucesso para o usuário: {}", user.getId());
    }

    private void validateStrongPassword(String password) {
        if (password == null || !PATTERN.matcher(password).matches()) {
            throw new IllegalArgumentException(
                "A senha deve conter pelo menos 8 caracteres, incluindo uma letra maiúscula, " +
                "uma minúscula, um número e um caractere especial (@#$%^&+=!_)."
            );
        }
    }
}