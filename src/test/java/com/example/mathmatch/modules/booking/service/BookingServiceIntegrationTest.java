package com.example.mathmatch.modules.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.booking.dto.BookingResponseDTO;
import com.example.mathmatch.modules.booking.dto.CreateBookingDTO;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository; 
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class BookingServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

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
        registry.add("spring.mail.username", () -> "test@mathmatch.com");
        registry.add("spring.mail.password", () -> "password");
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("spring.mail.port", () -> "587");
        registry.add("application.payment.platform-fee-percentage", () -> "0.20");
        registry.add("application.meeting.provider-url", () -> "http://mock.com");
        registry.add("application.meeting.room-prefix", () -> "test-");
    }

    @Autowired private BookingService bookingService;
    @Autowired private UserRepository userRepository;
    @Autowired private TutorProfileRepository tutorProfileRepository;
    @Autowired private AvailabilitySlotRepository slotRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private RedisTemplate<String, Object> redisTemplate;
    @Autowired private CacheManager cacheManager; 

    @MockitoBean private JavaMailSender mailSender; 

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
        
        redisTemplate.getConnectionFactory().getConnection().serverCommands().flushAll();

        tutorUser = userRepository.save(User.builder()
                .name("Tutor John")
                .email("tutor@test.com")
                .password("123")
                .role(Role.TUTOR)
                .build());

        tutorProfile = tutorProfileRepository.save(TutorProfile.builder()
                .user(tutorUser)
                .hourlyRateCents(10000)
                .build());

        studentUser = userRepository.save(User.builder()
                .name("Student Mary")
                .email("student@test.com")
                .password("123")
                .role(Role.STUDENT)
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

        CreateBookingDTO request = new CreateBookingDTO();
        request.setSlotId(slot.getId());
        request.setTutorId(tutorUser.getId());

        BookingResponseDTO response = bookingService.createBooking(studentUser.getId(), request);

        assertEquals(BookingStatus.PENDING_PAYMENT, response.getStatus());
        AvailabilitySlot updatedSlot = slotRepository.findById(slot.getId()).get();
        assertTrue(updatedSlot.isBooked(), "Slot deve estar marcado como ocupado no DB");

        // 
        assertFalse(redisTemplate.hasKey(cacheKey), "A chave 'tutor-slots' deveria ter sido removida do Redis após a reserva");
    }

    @Test
    @DisplayName("Concorrência Real: Dois alunos tentam reservar o mesmo slot ao mesmo tempo")
    void shouldPreventDoubleBookingConcurrently() throws InterruptedException {
        User student2 = userRepository.save(User.builder()
                .name("Student Rival")
                .email("rival@test.com")
                .password("123")
                .role(Role.STUDENT)
                .build());

        int numberOfThreads = 2;
        ExecutorService executorService = Executors.newFixedThreadPool(numberOfThreads);
        CountDownLatch latch = new CountDownLatch(numberOfThreads);
        
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        java.util.function.Consumer<UUID> task = (userId) -> {
            try {
                CreateBookingDTO req = new CreateBookingDTO();
                req.setSlotId(slot.getId());
                req.setTutorId(tutorUser.getId()); 
                
                bookingService.createBooking(userId, req);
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