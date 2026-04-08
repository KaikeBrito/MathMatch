package com.example.mathmatch.modules.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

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

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.booking.dto.BookingResponseDTO;
import com.example.mathmatch.modules.booking.dto.CreateBookingDTO;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.notifications.dto.EmailRequest;
import com.example.mathmatch.modules.payment.gateway.InvoiceGateway;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

import jakarta.mail.internet.MimeMessage;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
class BookingServiceIntegrationTest {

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
    
    @Autowired private BookingService bookingService;
    @Autowired private UserRepository userRepository;
    @Autowired private TutorProfileRepository tutorProfileRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private RedisTemplate<String, Object> redisTemplate;
    @Autowired private RedisConnectionFactory redisConnectionFactory;

    @MockitoBean
    private StreamMessageListenerContainer<String, ObjectRecord<String, EmailRequest>> streamListenerContainer;
    
    @MockitoBean
    private PaymentGateway paymentGateway;
    
    @MockitoBean 
    private InvoiceGateway invoiceGateway;

    private User tutorUser;
    private User studentUser;
    private TutorProfile tutorProfile;
    private AvailabilitySlot slot;

    @BeforeEach
    void setup() {
        bookingRepository.deleteAll();
        slotRepository.deleteAll();   
        tutorProfileRepository.deleteAll();
        userRepository.deleteAll();
        
        try {
            if (!redisConnectionFactory.getConnection().isClosed()) {
                redisConnectionFactory.getConnection().serverCommands().flushAll();
            }
        } catch (Exception e) {}

        tutorUser = userRepository.save(User.builder()
                .name("Tutor John")
                .email("tutor@test.com")
                .password("123")
                .role(Role.TUTOR)
                .active(true)
                .build());

        tutorProfile = tutorProfileRepository.save(TutorProfile.builder()
                .user(tutorUser)
                .hourlyRateCents(10000)
                .verificationStatus(com.example.mathmatch.modules.tutor.model.VerificationStatus.APPROVED)
                .build());

        studentUser = userRepository.save(User.builder()
                .name("Student Mary")
                .email("student@test.com")
                .password("123")
                .role(Role.STUDENT)
                .active(true)
                .build());

        slot = slotRepository.save(AvailabilitySlot.builder()
                .tutor(tutorProfile)
                .startTime(LocalDateTime.now().plusDays(2))
                .endTime(LocalDateTime.now().plusDays(2).plusHours(1))
                .isBooked(false)
                .version(0L)
                .build());
    }
    
    @Test
    @DisplayName("Integração: Deve criar reserva e LIMPAR cache do Redis")
    void shouldCreateBookingAndEvictCache() {
        String cacheKey = "tutor-slots::" + tutorUser.getId(); 
        redisTemplate.opsForValue().set(cacheKey, "DADOS VELHOS EM CACHE");
        
        assertTrue(redisTemplate.hasKey(cacheKey), "Cache deveria estar sujo antes do teste");

        CreateBookingDTO request = new CreateBookingDTO(
        	    slot.getId(),       // slotId
        	    tutorUser.getId()   // tutorId
        	);

        BookingResponseDTO response = bookingService.createBooking(studentUser.getId(), request);

        // 3. Validações
        assertEquals(BookingStatus.PENDING_PAYMENT, response.status());
        
        AvailabilitySlot updatedSlot = slotRepository.findById(slot.getId()).get();
        assertTrue(updatedSlot.isBooked(), "Slot deve estar marcado como ocupado no DB");

        // 4. Valida Cache Eviction
        assertFalse(redisTemplate.hasKey(cacheKey), "A chave 'tutor-slots' deveria ter sido removida do Redis");
    }

    @Test
    @DisplayName("Concorrência Real: Dois alunos tentam reservar o mesmo slot ao mesmo tempo")
    void shouldPreventDoubleBookingConcurrently() throws InterruptedException {
        User student2 = userRepository.save(User.builder()
                .name("Student Rival")
                .email("rival@test.com")
                .password("123")
                .role(Role.STUDENT)
                .active(true)
                .build());

        int numberOfThreads = 2;
        ExecutorService executorService = Executors.newFixedThreadPool(numberOfThreads);
        CountDownLatch latch = new CountDownLatch(numberOfThreads);
        
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        Consumer<UUID> task = (userId) -> {
            try {
            	CreateBookingDTO request = new CreateBookingDTO(
            		    slot.getId(),       // slotId
            		    tutorUser.getId()   // tutorId
            		);
                
                bookingService.createBooking(userId, request);
                successCount.incrementAndGet();
            } catch (Exception e) {
                failCount.incrementAndGet();
            } finally {
                latch.countDown();
            }
        };

        executorService.submit(() -> task.accept(studentUser.getId()));
        executorService.submit(() -> task.accept(student2.getId()));

        latch.await();

        assertEquals(1, successCount.get(), "Apenas 1 reserva deve ter sucesso");
        assertEquals(1, failCount.get(), "A outra reserva deve falhar devido à concorrência");
        
        AvailabilitySlot finalSlot = slotRepository.findById(slot.getId()).get();
        assertTrue(finalSlot.isBooked());
    }
}