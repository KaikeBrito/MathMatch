package com.example.mathmatch.modules.communication.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.connection.RedisConnectionFactory; 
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
import com.example.mathmatch.modules.communication.dto.ChatMessageDTO;
import com.example.mathmatch.modules.communication.model.ChatMessage;
import com.example.mathmatch.modules.communication.repository.ChatRepository;
import com.example.mathmatch.modules.payment.gateway.InvoiceGateway;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

import jakarta.mail.internet.MimeMessage;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
@Transactional 
class ChatServiceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @MockitoBean 
    private PaymentGateway paymentGateway;
    
    @MockitoBean 
    private InvoiceGateway invoiceGateway;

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
        
        registry.add("application.meeting.provider-url", () -> "http://mock.com");
        registry.add("application.meeting.room-prefix", () -> "test-");
        
        registry.add("application.meeting.livekit.url", () -> "wss://mock-livekit.com");
        registry.add("application.meeting.livekit.api-key", () -> "mock-key");
        registry.add("application.meeting.livekit.api-secret", () -> "mock-secret-key-that-must-be-long-enough");
        
        registry.add("asaas.api.url", () -> "http://mock-asaas.com");
        registry.add("asaas.api.key", () -> "mock-api-key");

        registry.add("spring.mail.username", () -> "test@mathmatch.com");
        registry.add("spring.mail.password", () -> "password");
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("spring.mail.port", () -> "587");
    }


    @Autowired 
    private ChatService chatService;
    
    @Autowired 
    private UserRepository userRepository;
    
    @Autowired 
    private TutorProfileRepository tutorProfileRepository;
    
    @Autowired 
    private AvailabilitySlotRepository availabilitySlotRepository;
    
    @Autowired 
    private BookingRepository bookingRepository;
    
    @Autowired 
    private ChatRepository chatRepository;
    
    @Autowired 
    private RedisConnectionFactory redisConnectionFactory;

    private User studentUser;
    private User tutorUser;
    private User randomUser; 

    @BeforeEach
    void setup() {
        cleanDb(); // Limpa tudo antes de começar

        studentUser = userRepository.save(User.builder()
                .name("Aluno Chat")
                .email("aluno@chat.com")
                .password("123")
                .role(Role.STUDENT)
                .active(true)
                .build());

        tutorUser = userRepository.save(User.builder()
                .name("Tutor Chat")
                .email("tutor@chat.com")
                .password("123")
                .role(Role.TUTOR)
                .active(true)
                .build());

        TutorProfile tutorProfile = TutorProfile.builder()
                .user(tutorUser)
                .hourlyRateCents(1000)
                .verificationStatus(com.example.mathmatch.modules.tutor.model.VerificationStatus.APPROVED)
                .build();
        tutorProfile = tutorProfileRepository.save(tutorProfile);

        randomUser = userRepository.save(User.builder()
                .name("Intruso")
                .email("intruso@chat.com")
                .password("123")
                .role(Role.STUDENT)
                .active(true)
                .build());

        AvailabilitySlot slot = AvailabilitySlot.builder()
                .tutor(tutorProfile)
                .startTime(LocalDateTime.now().minusHours(1))
                .endTime(LocalDateTime.now().plusHours(1))
                .isBooked(true)
                .build();
        slot = availabilitySlotRepository.save(slot);

        Booking booking = Booking.builder()
                .student(studentUser)
                .tutor(tutorProfile)
                .slot(slot)
                .priceAtBookingCents(1000)
                .status(BookingStatus.CONFIRMED)
                .reminderSent(false)
                .build();
        bookingRepository.save(booking);
    }
    
    private void cleanDb() {
        try {
            if (!redisConnectionFactory.getConnection().isClosed()) {
                redisConnectionFactory.getConnection().serverCommands().flushAll();
            }
        } catch (Exception e) {}

        chatRepository.deleteAll();
        bookingRepository.deleteAll();
        availabilitySlotRepository.deleteAll();
        tutorProfileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Integração: Deve enviar mensagem e recuperar histórico com sucesso")
    void shouldSendAndRetrieveMessageFlow() {
        ChatMessageDTO dto = new ChatMessageDTO(studentUser.getId(), tutorUser.getId(), "Oi, vamos ter aula?");
        
        ChatMessage savedMsg = chatService.saveMessage(studentUser.getId(), dto);

        assertNotNull(savedMsg.getId());
        assertEquals("Oi, vamos ter aula?", savedMsg.getContent());
        assertEquals(studentUser.getId(), savedMsg.getSender().getId()); 

        Page<ChatMessage> history = chatService.getChatHistory(tutorUser.getId(), studentUser.getId(), PageRequest.of(0, 10));
        
        assertEquals(1, history.getTotalElements());
        assertEquals(savedMsg.getId(), history.getContent().get(0).getId());

        chatService.markMessagesAsRead(tutorUser.getId(), studentUser.getId());
    }

    @Test
    @DisplayName("Integração: Histórico estável em leituras repetidas (simula reconexão do cliente)")
    void shouldReturnConsistentHistoryAcrossReloads() {
        chatService.saveMessage(studentUser.getId(),
                new ChatMessageDTO(studentUser.getId(), tutorUser.getId(), "primeira"));
        chatService.saveMessage(studentUser.getId(),
                new ChatMessageDTO(studentUser.getId(), tutorUser.getId(), "segunda"));

        Page<ChatMessage> firstLoad = chatService.getChatHistory(
                tutorUser.getId(), studentUser.getId(), PageRequest.of(0, 10));
        Page<ChatMessage> secondLoad = chatService.getChatHistory(
                tutorUser.getId(), studentUser.getId(), PageRequest.of(0, 10));

        assertEquals(2, firstLoad.getTotalElements());
        assertEquals(firstLoad.getTotalElements(), secondLoad.getTotalElements());
        var idsFirst = firstLoad.getContent().stream()
                .map(ChatMessage::getId)
                .sorted()
                .collect(Collectors.toList());
        var idsSecond = secondLoad.getContent().stream()
                .map(ChatMessage::getId)
                .sorted()
                .collect(Collectors.toList());
        assertEquals(idsFirst, idsSecond);
    }

    @Test
    @DisplayName("Integração: Deve impedir chat se não houver booking (FORBIDDEN)")
    void shouldBlockChatWithoutBooking() {
        ChatMessageDTO dto = new ChatMessageDTO(studentUser.getId(), randomUser.getId(), "Posso falar com vc?");

        assertThrows(ResponseStatusException.class, () -> {
            chatService.saveMessage(studentUser.getId(), dto);
        });
    }
}