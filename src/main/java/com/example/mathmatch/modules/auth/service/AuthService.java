package com.example.mathmatch.modules.auth.service;

import com.example.mathmatch.modules.auth.dto.AuthResponse;
import com.example.mathmatch.modules.auth.dto.LoginRequest;
import com.example.mathmatch.modules.auth.dto.SignupRequest;
import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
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

/**
 * Serviço responsável por todo o ciclo de vida de Autenticação e Autorização.
 * Gerencia Cadastro, Login, Recuperação de Senha e Validação de E-mail via Redis.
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

    /**
     * Realiza o cadastro de um novo usuário (Aluno ou Tutor).
     * 1. Salva no Postgres.
     * 2. Se for Tutor, cria o perfil inicial.
     * 3. Gera token de verificação no Redis (TTL 24h).
     * 4. Envia email assíncrono.
     * 5. Retorna o JWT para login imediato (estratégia de "Optimistic Login").
     */
    @Transactional
    public AuthResponse signup(SignupRequest request) {
        
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new RuntimeException("Email já cadastrado."); 
        }

        var user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .active(true)
                .isEmailVerified(false)
                .build();

        var savedUser = userRepository.save(user);

        if (request.getRole() == Role.TUTOR) {
            TutorProfile profile = TutorProfile.builder()
                    .user(savedUser)
                    .verified(false)
                    .balanceCents(0)
                    .build();
            tutorProfileRepository.save(profile);
        }

        String tokenUuid = UUID.randomUUID().toString();
        String redisKey = CONFIRM_PREFIX + tokenUuid;
        
        redisTemplate.opsForValue().set(redisKey, savedUser.getId().toString(), Duration.ofHours(24));

        String link = apiBaseUrl + "/api/v1/auth/confirm?token=" + tokenUuid;
        notificationService.sendAccountVerification(savedUser.getEmail(), savedUser.getName(), link);
        
        log.info("📧 [AUTH] Token Redis criado: {}. Email enviado para: {}", redisKey, savedUser.getEmail());
        
        var jwtToken = jwtService.generateToken(savedUser);

        return AuthResponse.builder()
                .token(jwtToken)
                .userId(savedUser.getId())
                .name(savedUser.getName())
                .role(savedUser.getRole().name())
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
            throw new IllegalStateException("Link inválido ou expirado. Solicite um novo envio.");
        }

        UUID userId = UUID.fromString(userIdStr);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Usuário não encontrado."));

        if (user.isEmailVerified()) {
            redisTemplate.delete(redisKey);
            return "Email já confirmado anteriormente.";
        }

        user.setEmailVerified(true);
        userRepository.save(user);

        redisTemplate.delete(redisKey);

        return "Email confirmado com sucesso! Você já pode aproveitar todos os recursos.";
    }

    /**
     * Autentica as credenciais e retorna um Token JWT.
     * Delega a validação de senha para o Spring Security (AuthenticationManager).
     */
    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
        );

        var user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado"));

        var jwtToken = jwtService.generateToken(user);

        return AuthResponse.builder()
                .token(jwtToken)
                .userId(user.getId())
                .name(user.getName())
                .role(user.getRole().name())
                .build();
    }

    /**
     * Inicia o fluxo de "Esqueci minha senha".
     * Gera um token de curta duração (30min) no Redis e envia por e-mail.
     */
    @Transactional
    public void forgotPassword(String email) {
        var userOptional = userRepository.findByEmail(email);
        if (userOptional.isEmpty()) {
            log.warn("Tentativa de reset de senha para email inexistente: {}", email);
            return; 
        }
        
        var user = userOptional.get();
        String token = UUID.randomUUID().toString();
        String redisKey = RESET_PREFIX + token;
        
        redisTemplate.opsForValue().set(redisKey, user.getId().toString(), Duration.ofMinutes(30));
        
        String link = frontendBaseUrl + "/reset-password?token=" + token;
        
        notificationService.sendPasswordReset(user.getEmail(), user.getName(), link);
        
        log.info("🔑 [RECUPERAÇÃO] Token Redis criado: {}. Email enviado.", redisKey);
    }

    /**
     * Finaliza o fluxo de recuperação, trocando a senha efetivamente.
     */
    @Transactional
    public void resetPassword(String token, String newPassword) {
        String redisKey = RESET_PREFIX + token;
        
        String userIdStr = (String) redisTemplate.opsForValue().get(redisKey);

        if (userIdStr == null) {
            throw new IllegalStateException("Link de recuperação expirado ou inválido.");
        }
        
        UUID userId = UUID.fromString(userIdStr);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Usuário não encontrado"));

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        redisTemplate.delete(redisKey);

        log.info("✅ Senha alterada via Redis Token para o usuário: {}", user.getEmail());
    }
}