package com.example.mathmatch.modules.communication.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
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
import com.example.mathmatch.modules.communication.dto.ChatMessageDTO;
import com.example.mathmatch.modules.communication.model.ChatMessage;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

@SpringBootTest
@ActiveProfiles("dev")
@Transactional
@Testcontainers
class ChatServiceIntegrationTest {

    // --- CONTAINERS (Postgres + Redis) ---
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7.0-alpine")
            .withExposedPorts(6379);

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


    @Autowired private ChatService chatService;
    @Autowired private UserRepository userRepository;
    @Autowired private TutorProfileRepository tutorProfileRepository;
    @Autowired private AvailabilitySlotRepository availabilitySlotRepository;
    @Autowired private BookingRepository bookingRepository;

    private User studentUser;
    private User tutorUser;
    private User randomUser; 

    @BeforeEach
    void setup() {
        studentUser = new User();
        studentUser.setName("Aluno Chat");
        studentUser.setEmail("aluno@chat.com");
        studentUser.setPassword("123");
        studentUser.setRole(Role.STUDENT);
        studentUser = userRepository.save(studentUser);

        tutorUser = new User();
        tutorUser.setName("Tutor Chat");
        tutorUser.setEmail("tutor@chat.com");
        tutorUser.setPassword("123");
        tutorUser.setRole(Role.TUTOR);
        tutorUser = userRepository.save(tutorUser);

        TutorProfile tutorProfile = new TutorProfile();
        tutorProfile.setUser(tutorUser);
        tutorProfile.setBalanceCents(0);
        TutorProfile savedTutorProfile = tutorProfileRepository.save(tutorProfile);

        randomUser = new User();
        randomUser.setName("Intruso");
        randomUser.setEmail("intruso@chat.com");
        randomUser.setPassword("123");
        randomUser.setRole(Role.STUDENT);
        randomUser = userRepository.save(randomUser);

        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now());
        slot.setEndTime(LocalDateTime.now().plusHours(1));
        
        slot.setTutor(savedTutorProfile); 

        AvailabilitySlot savedSlot = availabilitySlotRepository.save(slot);

        Booking booking = Booking.builder()
                .student(studentUser)
                .tutor(savedTutorProfile)
                .slot(savedSlot)
                .priceAtBookingCents(1000)
                .status(BookingStatus.CONFIRMED)
                .build();
        bookingRepository.save(booking);
    }

    @Test
    @DisplayName("Integração: Deve enviar mensagem e recuperar histórico com sucesso")
    void shouldSendAndRetrieveMessageFlow() {
        ChatMessageDTO dto = new ChatMessageDTO(studentUser.getId(), tutorUser.getId(), "Oi, vamos ter aula?");
        ChatMessage savedMsg = chatService.saveMessage(dto);

        assertNotNull(savedMsg.getId());
        assertEquals("Oi, vamos ter aula?", savedMsg.getContent());

        Page<ChatMessage> history = chatService.getChatHistory(tutorUser.getId(), studentUser.getId(), PageRequest.of(0, 10));
        
        assertEquals(1, history.getTotalElements());
        assertEquals(savedMsg.getId(), history.getContent().get(0).getId());

        chatService.markMessagesAsRead(tutorUser.getId(), studentUser.getId());
    }

    @Test
    @DisplayName("Integração: Deve impedir chat se não houver booking (FORBIDDEN)")
    void shouldBlockChatWithoutBooking() {
        ChatMessageDTO dto = new ChatMessageDTO(studentUser.getId(), randomUser.getId(), "Posso falar com vc?");

        assertThrows(ResponseStatusException.class, () -> {
            chatService.saveMessage(dto);
        });
    }
}