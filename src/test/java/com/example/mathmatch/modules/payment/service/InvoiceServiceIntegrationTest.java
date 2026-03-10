package com.example.mathmatch.modules.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import java.time.LocalDateTime;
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

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.payment.enums.InvoiceStatus;
import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.gateway.InvoiceGateway;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Invoice;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.repository.InvoiceRepository;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

import jakarta.mail.internet.MimeMessage;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
class InvoiceServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @MockitoBean
    private InvoiceGateway invoiceGateway;

    @MockitoBean 
    private PaymentGateway paymentGateway;

    @TestConfiguration
    static class TestConfig {
        @Bean 
        @Primary 
        public JavaMailSender javaMailSender() {
            JavaMailSender s = mock(JavaMailSender.class);
            doReturn(mock(MimeMessage.class)).when(s).createMimeMessage();
            return s;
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

    @Autowired private InvoiceService invoiceService;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private TutorProfileRepository tutorRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private RedisConnectionFactory redisConnectionFactory;

    private Payment savedPayment;

    @BeforeEach
    void setup() {
        invoiceRepository.deleteAll();
        paymentRepository.deleteAll();
        bookingRepository.deleteAll();
        slotRepository.deleteAll();
        tutorRepository.deleteAll();
        userRepository.deleteAll();
        try { 
        	redisConnectionFactory.getConnection().serverCommands().flushAll(); 
        } catch (Exception e) {
        }

        User tutorUser = userRepository.save(User.builder().name("Tutor NF").email("nf@tutor.com").password("123").role(Role.TUTOR).build());
        User student = userRepository.save(User.builder().name("Student").email("st@udent.com").password("123").role(Role.STUDENT).build());
        TutorProfile tutor = tutorRepository.save(TutorProfile.builder().user(tutorUser).build());
        
        AvailabilitySlot slot = slotRepository.save(AvailabilitySlot.builder()
                .tutor(tutor).startTime(LocalDateTime.now()).endTime(LocalDateTime.now().plusHours(1)).build());

        Booking booking = bookingRepository.save(Booking.builder()
                .student(student).tutor(tutor).slot(slot).priceAtBookingCents(5000).status(BookingStatus.COMPLETED).build());

        savedPayment = paymentRepository.save(Payment.builder()
                .booking(booking)
                .grossAmountCents(5000)
                .platformFeeCents(1000)
                .netAmountCents(4000)
                .method(PaymentMethod.PIX)
                .status(PaymentStatus.APPROVED)
                .build());
    }

    @Test
    @DisplayName("Async Integration: Deve gerar NF em segundo plano (Status ISSUED)")
    void shouldProcessInvoiceAsyncSuccessfully() {

    	doReturn("EXT-REF-999").when(invoiceGateway).issueInvoice(any(), any());

        invoiceService.generatePlatformInvoice(savedPayment.getId());

        Awaitility.await()
            .atMost(2, TimeUnit.SECONDS)
            .untilAsserted(() -> {
                Invoice invoice = invoiceRepository.findByPaymentId(savedPayment.getId()).orElse(null);
                
                assertThat(invoice).isNotNull();
                assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.ISSUED);
                assertThat(invoice.getExternalInvoiceNumber()).isEqualTo("EXT-REF-999");
            });
    }

    @Test
    @DisplayName("Async Integration: Deve salvar erro no banco se Gateway falhar")
    void shouldSetErrorStatusAsyncWhenGatewayFails() {
        doThrow(new RuntimeException("Gateway Down")).when(invoiceGateway).issueInvoice(any(), any());

        invoiceService.generatePlatformInvoice(savedPayment.getId());

        Awaitility.await()
            .atMost(2, TimeUnit.SECONDS)
            .untilAsserted(() -> {
                Invoice invoice = invoiceRepository.findByPaymentId(savedPayment.getId()).orElse(null);
                
                assertThat(invoice).isNotNull();
                assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.ERROR);
            });
    }
}