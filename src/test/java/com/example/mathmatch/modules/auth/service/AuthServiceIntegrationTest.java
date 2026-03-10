package com.example.mathmatch.modules.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.example.mathmatch.modules.auth.dto.AuthResponse;
import com.example.mathmatch.modules.auth.dto.SignupRequest;
import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.notifications.dto.EmailRequest;

import jakarta.mail.internet.MimeMessage;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
class AuthServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @TestConfiguration
    static class TestConfig {
        @Bean
        @Primary
        public JavaMailSender javaMailSender() {
            JavaMailSender mailSender = mock(JavaMailSender.class);
            MimeMessage mimeMessage = mock(MimeMessage.class);
            doReturn(mimeMessage).when(mailSender).createMimeMessage();
            return mailSender;
        }
    }
    
    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", redis::getFirstMappedPort);
        
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "update");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("application.api.base-url", () -> "http://localhost:8080");
        registry.add("application.frontend.base-url", () -> "http://localhost:3000");
        
        registry.add("application.security.jwt.secret-key", () -> "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970");
        registry.add("application.security.jwt.expiration", () -> 3600000);
        registry.add("application.security.jwt.refresh-token", () -> 86400000);
        
        // Chaves específicas do Payment Service
        registry.add("application.payment.platform-fee-percentage", () -> "0.20");
        registry.add("application.payment.webhook-secret", () -> "test-secret-key-123");
        
        registry.add("asaas.api.url", () -> "http://mock-asaas.com"); // URL Fictícia
        registry.add("asaas.api.key", () -> "mock-key");              // Chave Fictícia
       
        registry.add("application.meeting.provider-url", () -> "http://mock.com");
        registry.add("application.meeting.room-prefix", () -> "test-");
        
        registry.add("application.meeting.livekit.url", () -> "wss://mock-livekit.com");
        registry.add("application.meeting.livekit.api-key", () -> "mock-key");
        registry.add("application.meeting.livekit.api-secret", () -> "mock-secret-key-that-must-be-long-enough");
        
        registry.add("spring.mail.username", () -> "test@mathmatch.com");
        registry.add("spring.mail.password", () -> "password");
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("spring.mail.port", () -> "587");
    }

    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RedisTemplate<String, Object> redisTemplate;
    @Autowired private RedisConnectionFactory redisConnectionFactory;

    @MockitoBean
    private StreamMessageListenerContainer<String, ObjectRecord<String, EmailRequest>> streamListenerContainer;

    @BeforeEach
    void setup() {
        userRepository.deleteAll();
        
        try {
            redisConnectionFactory.getConnection().serverCommands().flushAll();
        } catch (Exception e) {
            // Ignora erros de conexão fechada
        }
    }

    @Test
    @DisplayName("Integração: Signup deve gravar no Postgres e Token no Redis")
    void shouldPersistUserInPostgresAndTokenInRedis() {
        SignupRequest request = new SignupRequest("Integration User", "integration@test.com", "Calado123!", Role.STUDENT, "12345678900", "11999999999",  LocalDate.of(2000, 1, 1));

        AuthResponse response = authService.signup(request);

        assertThat(response).isNotNull();
        assertThat(response.accessToken()).isNotBlank();

        User user = userRepository.findByEmail("integration@test.com").orElseThrow();
        assertThat(user.getId()).isNotNull();
        assertThat(user.isEmailVerified()).isFalse();

        Awaitility.await()
            .atMost(5, TimeUnit.SECONDS)
            .untilAsserted(() -> {
                Set<String> keys = redisTemplate.keys("auth:confirm:*");
                assertThat(keys).isNotEmpty();
                
                String key = keys.iterator().next(); 
                Object storedValue = redisTemplate.opsForValue().get(key);
                
                assertThat(storedValue.toString()).isEqualTo(user.getId().toString());
            });
    }

    @Test
    @DisplayName("Integração: ConfirmToken deve validar e ativar usuário")
    void shouldVerifyUserAndCleanRedis() {
        User user = User.builder()
                .name("To Confirm")
                .email("confirm@test.com")
                .password("pass")
                .role(Role.STUDENT)
                .isEmailVerified(false)
                .active(true)
                .build();
        user = userRepository.save(user);

        String tokenUuid = UUID.randomUUID().toString();
        String redisKey = "auth:confirm:" + tokenUuid;
        
        redisTemplate.opsForValue().set(redisKey, user.getId().toString(), Duration.ofHours(1));

        String result = authService.confirmToken(tokenUuid);

        assertThat(result).contains("confirmado"); 

        User updatedUser = userRepository.findById(user.getId()).orElseThrow();
        assertTrue(updatedUser.isEmailVerified());

        Object tokenValue = redisTemplate.opsForValue().get(redisKey);
        assertThat(tokenValue).isNull(); 
    }
}