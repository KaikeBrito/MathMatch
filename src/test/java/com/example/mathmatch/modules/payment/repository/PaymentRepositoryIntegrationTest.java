package com.example.mathmatch.modules.payment.repository;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.student.dto.StudentPaymentHistoryItemDTO;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

@SpringBootTest(webEnvironment = WebEnvironment.NONE)
@Testcontainers
@ActiveProfiles("test")
class PaymentRepositoryIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");
    
    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @TestConfiguration
    static class TestConfig {
        @Bean
        @Primary
        public org.springframework.mail.javamail.JavaMailSender javaMailSender() {
            var mailSender = mock(org.springframework.mail.javamail.JavaMailSender.class);
            MimeMessage mimeMessage = mock(MimeMessage.class);
            doReturn(mimeMessage).when(mailSender).createMimeMessage();
            return mailSender;
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", redis::getFirstMappedPort);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");

        // Propriedades mínimas para subir o contexto completo (Security/Payments)
        registry.add("application.security.jwt.secret-key", () -> "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970");
        registry.add("application.security.jwt.expiration", () -> 3600000);
        registry.add("application.security.jwt.refresh-token", () -> 86400000);
        registry.add("application.payment.platform-fee-percentage", () -> "0.20");
        registry.add("application.payment.webhook-secret", () -> "test-secret-key-123");
        registry.add("application.api.base-url", () -> "http://localhost:8080");
        registry.add("application.frontend.base-url", () -> "http://localhost:3000");
        registry.add("application.meeting.provider-url", () -> "http://mock.com");
        registry.add("application.meeting.room-prefix", () -> "test-");
        registry.add("application.meeting.livekit.url", () -> "wss://mock-livekit.com");
        registry.add("application.meeting.livekit.api-key", () -> "mock-key");
        registry.add("application.meeting.livekit.api-secret", () -> "mock-secret-key-that-must-be-long-enough");

        registry.add("spring.mail.username", () -> "test@mathmatch.com");
        registry.add("spring.mail.password", () -> "password");
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("spring.mail.port", () -> "587");

        // Payment gateway placeholders
        registry.add("asaas.api.url", () -> "http://localhost:9999");
        registry.add("asaas.api.key", () -> "test-asaas-key");
    }

    @Autowired private UserRepository userRepository;
    @Autowired private TutorProfileRepository tutorProfileRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private PaymentRepository paymentRepository;

    @Test
    @DisplayName("Deve listar histórico de pagamentos do aluno com tutorName")
    void shouldReturnStudentPaymentHistory() {
        User student = userRepository.save(User.builder()
                .name("Aluno")
                .email("aluno@test.com")
                .password("x")
                .role(Role.STUDENT)
                .active(true)
                .build());

        User tutorUser = userRepository.save(User.builder()
                .name("Tutor")
                .email("tutor@test.com")
                .password("x")
                .role(Role.TUTOR)
                .active(true)
                .build());

        TutorProfile tutor = tutorProfileRepository.save(TutorProfile.builder()
                .user(tutorUser)
                .hourlyRateCents(10000)
                .verificationStatus(com.example.mathmatch.modules.tutor.model.VerificationStatus.APPROVED)
                .build());

        AvailabilitySlot slot = slotRepository.save(AvailabilitySlot.builder()
                .tutor(tutor)
                .startTime(LocalDateTime.now().minusDays(2))
                .endTime(LocalDateTime.now().minusDays(2).plusHours(1))
                .isBooked(true)
                .build());

        Booking booking = bookingRepository.save(Booking.builder()
                .student(student)
                .tutor(tutor)
                .slot(slot)
                .priceAtBookingCents(10000)
                .status(BookingStatus.CONFIRMED)
                .build());

        paymentRepository.save(Payment.builder()
                .booking(booking)
                .method(PaymentMethod.PIX)
                .grossAmountCents(10000)
                .platformFeeCents(2000)
                .netAmountCents(8000)
                .status(PaymentStatus.APPROVED)
                .build());

        List<StudentPaymentHistoryItemDTO> history = paymentRepository.findStudentPaymentHistory(
                student.getId(),
                org.springframework.data.domain.PageRequest.of(0, 10)
        );

        assertFalse(history.isEmpty());
        assertEquals("Tutor", history.get(0).tutorName());
        assertEquals(10000, history.get(0).amountCents());
    }
}

