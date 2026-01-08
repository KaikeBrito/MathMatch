package com.example.mathmatch.modules.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.model.PaymentMethod;
import com.example.mathmatch.modules.payment.model.PaymentStatus;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

import jakarta.persistence.EntityManager;

@SpringBootTest
@ActiveProfiles("dev") 
@Transactional
@Testcontainers 
class PaymentServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7.0-alpine")
            .withExposedPorts(6379);
    // ---------------------------------------------------------------
    @Autowired private EntityManager entityManager;
    @Autowired private PaymentService paymentService;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private TutorProfileRepository tutorProfileRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AvailabilitySlotRepository availabilitySlotRepository;

    @MockitoBean private PaymentGateway paymentGateway;
    @MockitoBean private NotificationService notificationService;
    @MockitoBean private StringRedisTemplate redisTemplate;

    private Payment savedPayment;
    private TutorProfile savedTutor;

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
        registry.add("application.security.jwt.expiration-seconds", () -> 3600);
        registry.add("application.payment.platform-fee-percentage", () -> "0.20");
        registry.add("application.meeting.provider-url", () -> "http://mock.com");
        registry.add("application.meeting.room-prefix", () -> "test-");
    }

    @BeforeEach
    void setupDatabase() {
        User student = new User();
        student.setName("Student");
        student.setEmail("s@mail.com");
        student.setPassword("123");
        student.setRole(Role.STUDENT);
        student = userRepository.save(student);

        User tutorUser = new User();
        tutorUser.setName("Tutor");
        tutorUser.setEmail("t@mail.com");
        tutorUser.setPassword("123");
        tutorUser.setRole(Role.TUTOR);
        tutorUser = userRepository.save(tutorUser);
        
        savedTutor = new TutorProfile();
        savedTutor.setUser(tutorUser);
        savedTutor.setBalanceCents(0);
        savedTutor = tutorProfileRepository.save(savedTutor);
        
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now());
        slot.setEndTime(LocalDateTime.now().plusHours(1));
        slot.setTutor(savedTutor);
        AvailabilitySlot savedSlot = availabilitySlotRepository.save(slot);
        
        Booking booking = Booking.builder()
                .student(student)
                .tutor(savedTutor)
                .priceAtBookingCents(5000)
                .status(BookingStatus.PENDING_PAYMENT)
                .slot(savedSlot)
                .build();
        Booking savedBooking = bookingRepository.save(booking);

        savedPayment = Payment.builder()
                .booking(savedBooking)
                .grossAmountCents(5000)
                .netAmountCents(4500)
                .platformFeeCents(500)
                .method(PaymentMethod.PIX)
                .status(PaymentStatus.PENDING)
                .externalReference("EXT_REF_123")
                .build();
        paymentRepository.save(savedPayment);
    }

    @Test
    @DisplayName("Integração: Deve confirmar pagamento e atualizar saldo no banco")
    void shouldExecuteFullApprovalCycle() {
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);

        paymentService.executePaymentApproval(savedPayment);

        entityManager.flush();
        entityManager.clear();
        
        Payment updatedPayment = paymentRepository.findById(savedPayment.getId()).orElseThrow();
        assertEquals(PaymentStatus.APPROVED, updatedPayment.getStatus());

        Booking updatedBooking = bookingRepository.findById(savedPayment.getBooking().getId()).orElseThrow();
        assertEquals(BookingStatus.CONFIRMED, updatedBooking.getStatus());
        assertNotNull(updatedBooking.getMeetingUrl());

        TutorProfile updatedProfile = tutorProfileRepository.findById(savedTutor.getId())
                .orElseThrow(() -> new RuntimeException("Perfil não encontrado"));
        
        assertEquals(4500, updatedProfile.getBalanceCents()); 
    }
}