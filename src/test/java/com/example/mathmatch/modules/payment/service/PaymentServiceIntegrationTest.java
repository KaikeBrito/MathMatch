package com.example.mathmatch.modules.payment.service;

import static org.junit.Assert.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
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
import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.enums.WalletGatewayStatus;
import com.example.mathmatch.modules.payment.gateway.InvoiceGateway;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.model.Wallet;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.payment.repository.WalletRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

import jakarta.mail.internet.MimeMessage;
import jakarta.persistence.EntityManager;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test") 
@Transactional
@Testcontainers
class PaymentServiceIntegrationTest {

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

    @Autowired private EntityManager entityManager;
    @Autowired private PaymentService paymentService;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private TutorProfileRepository tutorProfileRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AvailabilitySlotRepository availabilitySlotRepository;
    @Autowired private WalletRepository walletRepository;
    @Autowired private RedisConnectionFactory redisConnectionFactory;

    @MockitoBean private PaymentGateway paymentGateway;
    
    @MockitoBean private InvoiceGateway invoiceGateway;

    private Payment savedPayment;
    private TutorProfile savedTutor;
    private Wallet savedWallet;

    @BeforeEach
    void setupDatabase() {
        try {
            if (!redisConnectionFactory.getConnection().isClosed()) {
                redisConnectionFactory.getConnection().serverCommands().flushAll();
            }
        } catch (Exception e) {}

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
        savedTutor = tutorProfileRepository.save(savedTutor);
        
        savedWallet = Wallet.builder()
                .tutor(savedTutor)
                .balanceCents(0)
                .gatewayAccountId("acct_TEST")
                .gatewayStatus(WalletGatewayStatus.ACTIVE)
                .build();
        walletRepository.save(savedWallet);
        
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
    @DisplayName("Integração: Deve confirmar pagamento, atualizar saldo e gerar transação")
    void shouldExecuteFullApprovalCycle() {

        when(invoiceGateway.issueInvoice(any(), any())).thenReturn("NF-12345");

        paymentService.executePaymentApproval(savedPayment);

        entityManager.flush();
        entityManager.clear();
        
        Payment updatedPayment = paymentRepository.findById(savedPayment.getId()).orElseThrow();
        assertEquals(PaymentStatus.APPROVED, updatedPayment.getStatus());

        Booking updatedBooking = bookingRepository.findById(savedPayment.getBooking().getId()).orElseThrow();
        assertEquals(BookingStatus.CONFIRMED, updatedBooking.getStatus());
        assertNull(updatedBooking.getMeetingUrl());

        Wallet updatedWallet = walletRepository.findByTutorId(savedTutor.getId()).orElseThrow();
        assertEquals(4500, updatedWallet.getBalanceCents());
        
    }

    @Test
    @DisplayName("Integração: webhook HMAC PAYMENT_APPROVED completa reserva e saldo (jornada pagamento)")
    void shouldApprovePaymentViaWebhookEndToEnd() throws Exception {
        when(invoiceGateway.issueInvoice(any(), any())).thenReturn("NF-WH-1");

        String payload = """
                {"id":"wh-int-1","type":"PAYMENT_APPROVED","data":{"id":"EXT_REF_123","status":"RECEIVED"}}
                """.trim();

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-secret-key-123".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));

        WebhookEvent event = WebhookEvent.builder()
                .id("wh-int-1")
                .eventType("PAYMENT_APPROVED")
                .externalId("EXT_REF_123")
                .payloadStatus("RECEIVED")
                .build();

        paymentService.processWebhook(event, null, signature, payload);

        entityManager.flush();
        entityManager.clear();

        Payment updatedPayment = paymentRepository.findById(savedPayment.getId()).orElseThrow();
        assertEquals(PaymentStatus.APPROVED, updatedPayment.getStatus());

        Booking updatedBooking = bookingRepository.findById(savedPayment.getBooking().getId()).orElseThrow();
        assertEquals(BookingStatus.CONFIRMED, updatedBooking.getStatus());

        Wallet updatedWallet = walletRepository.findByTutorId(savedTutor.getId()).orElseThrow();
        assertEquals(4500, updatedWallet.getBalanceCents());
    }
}