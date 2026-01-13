package com.example.mathmatch.modules.review.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.payment.enums.WalletGatewayStatus;
import com.example.mathmatch.modules.payment.model.Wallet;
import com.example.mathmatch.modules.payment.repository.WalletRepository;
import com.example.mathmatch.modules.review.dto.CreateReviewDTO;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.mail.internet.MimeMessage;
import jakarta.persistence.EntityManager;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Transactional
@Testcontainers
class ReviewServiceIntegrationTest {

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
        // Infra
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", redis::getFirstMappedPort);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "update");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        
        // App Core
        registry.add("application.api.base-url", () -> "http://localhost:8080");
        registry.add("application.frontend.base-url", () -> "http://localhost:3000");
        
        // === CORREÇÃO: Configurações de Segurança Atualizadas ===
        registry.add("application.security.jwt.secret-key", () -> "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970");
        
        // 1. Mudado de expiration-seconds para expiration (milissegundos)
        registry.add("application.security.jwt.expiration", () -> 3600000); 
        
        // 2. Adicionado o Refresh Token que estava faltando e quebrando o teste
        registry.add("application.security.jwt.refresh-token", () -> 86400000);
        
        // 3. Adicionado Webhook Secret (necessário para o contexto do PaymentService subir)
        registry.add("application.payment.webhook-secret", () -> "test-secret-key-123");
        registry.add("application.payment.platform-fee-percentage", () -> "0.20");
        
        // Mock Providers
        registry.add("spring.mail.username", () -> "test@mathmatch.com");
        registry.add("spring.mail.password", () -> "password");
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("spring.mail.port", () -> "587");
        registry.add("application.meeting.provider-url", () -> "http://mock.com");
        registry.add("application.meeting.room-prefix", () -> "test-");
    }

    @Autowired private ReviewService reviewService;
    @Autowired private UserRepository userRepository;
    @Autowired private TutorProfileRepository tutorProfileRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private AvailabilitySlotRepository availabilitySlotRepository;
    @Autowired private EntityManager entityManager;
    
    // Injeção do WalletRepository (necessária devido à refatoração do saldo)
    @Autowired private WalletRepository walletRepository;
    
    // Redis Connection Factory para limpeza segura
    @Autowired private RedisConnectionFactory redisConnectionFactory; 

    // Mocks de infraestrutura externa
    @MockitoBean private com.example.mathmatch.modules.payment.gateway.PaymentGateway paymentGateway;
    @MockitoBean private com.example.mathmatch.modules.payment.gateway.InvoiceGateway invoiceGateway;
    @MockitoBean private com.example.mathmatch.modules.notifications.service.NotificationService notificationService;

    private User studentUser;
    private TutorProfile savedTutorProfile;
    private Booking finishedBooking;

    @BeforeEach
    void setup() {
        // Limpeza Segura do Redis
        try {
            if (!redisConnectionFactory.getConnection().isClosed()) {
                redisConnectionFactory.getConnection().serverCommands().flushAll();
            }
        } catch (Exception e) {}

        // Limpeza dos repositórios
        bookingRepository.deleteAll();
        availabilitySlotRepository.deleteAll();
        walletRepository.deleteAll();
        tutorProfileRepository.deleteAll();
        userRepository.deleteAll();

        // 1. Cria Aluno
        studentUser = new User();
        studentUser.setName("Aluno Review");
        studentUser.setEmail("aluno@review.com");
        studentUser.setPassword("123");
        studentUser.setRole(Role.STUDENT);
        studentUser.setActive(true);
        studentUser = userRepository.save(studentUser);

        // 2. Cria Tutor
        User tutorUser = new User();
        tutorUser.setName("Tutor Review");
        tutorUser.setEmail("tutor@review.com");
        tutorUser.setPassword("123");
        tutorUser.setRole(Role.TUTOR);
        tutorUser.setActive(true);
        userRepository.save(tutorUser);

        // 3. Cria Perfil do Tutor
        savedTutorProfile = new TutorProfile();
        savedTutorProfile.setUser(tutorUser);
        savedTutorProfile.setAverageRating(0.0);
        savedTutorProfile.setReviewCount(0);
        savedTutorProfile = tutorProfileRepository.save(savedTutorProfile);
        
        // 4. Cria Wallet (Obrigatória agora)
        Wallet wallet = Wallet.builder()
                .tutor(savedTutorProfile)
                .balanceCents(0)
                .gatewayAccountId("acct_review_test")
                .gatewayStatus(WalletGatewayStatus.ACTIVE)
                .build();
        walletRepository.save(wallet);

        // 5. Cria Slot (Passado)
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now().minusHours(2));
        slot.setEndTime(LocalDateTime.now().minusHours(1));
        slot.setTutor(savedTutorProfile);
        slot.setBooked(true);
        AvailabilitySlot savedSlot = availabilitySlotRepository.save(slot);

        // 6. Cria Booking (Confirmado)
        finishedBooking = Booking.builder()
                .student(studentUser)
                .tutor(savedTutorProfile)
                .slot(savedSlot)
                .priceAtBookingCents(5000)
                .status(BookingStatus.CONFIRMED)
                .reminderSent(false)
                .build();
        bookingRepository.save(finishedBooking);
    }

    @Test
    @DisplayName("Integração: Cria review, atualiza média do tutor e verifica persistência")
    void shouldCreateReviewAndUpdateTutorStats() {
        CreateReviewDTO dto = new CreateReviewDTO(finishedBooking.getId(), 5, "Excelente tutor!");

        reviewService.createReview(studentUser.getId(), dto);

        entityManager.flush();
        entityManager.clear();

        TutorProfile updatedTutor = tutorProfileRepository.findById(savedTutorProfile.getId()).orElseThrow();
        
        assertEquals(5.0, updatedTutor.getAverageRating());
        assertEquals(1, updatedTutor.getReviewCount());

        createSecondBookingAndReview(updatedTutor);
        
        entityManager.flush();
        entityManager.clear();

        TutorProfile finalTutor = tutorProfileRepository.findById(savedTutorProfile.getId()).orElseThrow();
        assertEquals(4.0, finalTutor.getAverageRating());
        assertEquals(2, finalTutor.getReviewCount());
    }

    @Test
    @DisplayName("Integração: Deve impedir review duplicada no mesmo booking")
    void shouldPreventDuplicateReview() {
        CreateReviewDTO dto = new CreateReviewDTO(finishedBooking.getId(), 5, "Review 1");
        
        reviewService.createReview(studentUser.getId(), dto);

        assertThrows(ResponseStatusException.class, () -> {
            reviewService.createReview(studentUser.getId(), dto);
        });
    }

    private void createSecondBookingAndReview(TutorProfile tutor) {
        AvailabilitySlot slot2 = new AvailabilitySlot();
        slot2.setStartTime(LocalDateTime.now().minusHours(4));
        slot2.setEndTime(LocalDateTime.now().minusHours(3));
        slot2.setTutor(tutor);
        slot2.setBooked(true);
        availabilitySlotRepository.save(slot2);

        Booking booking2 = Booking.builder()
                .student(studentUser)
                .tutor(tutor)
                .slot(slot2)
                .priceAtBookingCents(5000)
                .status(BookingStatus.CONFIRMED)
                .reminderSent(false)
                .build();
        bookingRepository.save(booking2);

        CreateReviewDTO dto2 = new CreateReviewDTO(booking2.getId(), 3, "Mediano");
        reviewService.createReview(studentUser.getId(), dto2);
    }
}