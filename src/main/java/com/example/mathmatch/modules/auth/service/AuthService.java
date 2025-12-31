package com.example.mathmatch.modules.auth.service;

import com.example.mathmatch.modules.auth.dto.AuthResponse;
import com.example.mathmatch.modules.auth.dto.LoginRequest;
import com.example.mathmatch.modules.auth.dto.SignupRequest;
import com.example.mathmatch.modules.auth.model.ConfirmationToken;
import com.example.mathmatch.modules.auth.model.PasswordResetToken;
import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.ConfirmationTokenRepository;
import com.example.mathmatch.modules.auth.repository.PasswordTokenRepository;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final TutorProfileRepository tutorProfileRepository;
    private final PasswordTokenRepository passwordTokenRepository;
    private final ConfirmationTokenRepository confirmationTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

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
                    .build();
            tutorProfileRepository.save(profile);
        }

        String tokenUuid = UUID.randomUUID().toString();
        
        ConfirmationToken token = ConfirmationToken.builder()
                .token(tokenUuid)
                .createdAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusHours(24))
                .user(savedUser)
                .build();

        confirmationTokenRepository.save(token);

        System.out.println("📧 [SIMULAÇÃO DE EMAIL] Clique para confirmar: http://localhost:8080/api/v1/auth/confirm?token=" + tokenUuid);

        var jwtToken = jwtService.generateToken(savedUser);

        return AuthResponse.builder()
                .token(jwtToken)
                .userId(savedUser.getId())
                .name(savedUser.getName())
                .role(savedUser.getRole().name())
                .build();
    }

    @Transactional
    public String confirmToken(String token) {
        ConfirmationToken confirmationToken = confirmationTokenRepository.findByToken(token)
                .orElseThrow(() -> new IllegalStateException("Token de confirmação não encontrado"));

        if (confirmationToken.getConfirmedAt() != null) {
            throw new IllegalStateException("Email já confirmado anteriormente.");
        }

        LocalDateTime expiredAt = confirmationToken.getExpiresAt();
        if (expiredAt.isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("Este token expirou. Solicite um novo envio.");
        }

        confirmationTokenRepository.updateConfirmedAt(token, LocalDateTime.now());

        enableUser(confirmationToken.getUser().getEmail());

        return "Email confirmado com sucesso! Você já pode aproveitar todos os recursos.";
    }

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

    public void forgotPassword(String email) {
        var userOptional = userRepository.findByEmail(email);
        if (userOptional.isEmpty()) {
            return; 
        }
        var user = userOptional.get();
        String token = UUID.randomUUID().toString();
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .token(token)
                .user(user)
                .expiryDate(LocalDateTime.now().plusMinutes(30))
                .build();
        
        passwordTokenRepository.save(resetToken);
        System.out.println("🔑 [RECUPERAÇÃO] Link: http://localhost:8080/reset-password?token=" + token);
    }

    private void enableUser(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado durante ativação"));
        
        user.setEmailVerified(true); 
        userRepository.save(user);
        
        System.out.println("Usuário " + email + " marcado como VERIFICADO.");
    }
}