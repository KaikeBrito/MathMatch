package com.example.mathmatch.modules.booking.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.dto.VideoRoomCredentialsDTO;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;

@ExtendWith(MockitoExtension.class)
class MeetingOrchestratorServiceTest {

    @InjectMocks
    private MeetingOrchestratorService orchestratorService;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private LiveKitTokenService liveKitTokenService;

    private User student;
    private User tutorUser;
    private User stranger;
    private Booking booking;
    private AvailabilitySlot slot;

    @BeforeEach
    void setUp() {
        student = new User();
        student.setId(UUID.randomUUID());
        student.setName("Student");

        tutorUser = new User();
        tutorUser.setId(UUID.randomUUID());
        tutorUser.setName("Tutor");

        stranger = new User();
        stranger.setId(UUID.randomUUID());

        TutorProfile tutorProfile = new TutorProfile();
        tutorProfile.setUser(tutorUser);

        slot = new AvailabilitySlot();
        // Configura a aula para acontecer exatamenta AGORA (dentro da janela de tolerância)
        slot.setStartTime(LocalDateTime.now().minusMinutes(5));
        slot.setEndTime(LocalDateTime.now().plusHours(1));

        booking = Booking.builder()
                .id(UUID.randomUUID())
                .student(student)
                .tutor(tutorProfile)
                .slot(slot)
                .status(BookingStatus.CONFIRMED)
                .build();
    }

    @Test
    @DisplayName("Deve gerar credenciais com sucesso para o Aluno (Participante)")
    void shouldGenerateCredentialsForStudent() {
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(liveKitTokenService.generateRoomToken(anyString(), anyString(), anyString(), eq(false)))
                .thenReturn("mocked-student-jwt");
        when(liveKitTokenService.getLiveKitUrl()).thenReturn("wss://mock.com");

        VideoRoomCredentialsDTO credentials = orchestratorService.joinMeeting(booking.getId(), student);

        assertNotNull(credentials);
        assertEquals("mocked-student-jwt", credentials.token());
        assertEquals("wss://mock.com", credentials.wsUrl());
        assertTrue(credentials.roomName().contains(booking.getId().toString()));
    }

    @Test
    @DisplayName("Deve gerar credenciais com sucesso para o Tutor (Admin)")
    void shouldGenerateCredentialsForTutor() {
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(liveKitTokenService.generateRoomToken(anyString(), anyString(), anyString(), eq(true)))
                .thenReturn("mocked-tutor-jwt");

        VideoRoomCredentialsDTO credentials = orchestratorService.joinMeeting(booking.getId(), tutorUser);

        assertNotNull(credentials);
        assertEquals("mocked-tutor-jwt", credentials.token());
    }

    @Test
    @DisplayName("Deve lançar 404 se a reserva não existir")
    void shouldThrow404IfBookingNotFound() {
        when(bookingRepository.findById(any())).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, 
                () -> orchestratorService.joinMeeting(UUID.randomUUID(), student));
        
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    @DisplayName("Deve lançar 403 se o status não for CONFIRMED")
    void shouldThrow403IfNotConfirmed() {
        booking.setStatus(BookingStatus.PENDING_PAYMENT);
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, 
                () -> orchestratorService.joinMeeting(booking.getId(), student));
        
        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
    }

    @Test
    @DisplayName("Deve lançar 403 se o usuário não pertencer à reserva (Estranho/Hacker)")
    void shouldThrow403IfUserIsStranger() {
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, 
                () -> orchestratorService.joinMeeting(booking.getId(), stranger));
        
        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
    }

    @Test
    @DisplayName("Deve lançar 400 se tentar entrar muito Cedo (> 15 min antes da aula)")
    void shouldThrow400IfTooEarly() {
        // Aula vai começar daqui a 30 minutos
        slot.setStartTime(LocalDateTime.now().plusMinutes(30));
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, 
                () -> orchestratorService.joinMeeting(booking.getId(), student));
        
        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertTrue(exception.getReason().contains("15 minutos"));
    }

    @Test
    @DisplayName("Deve lançar 410 (GONE) se a aula já acabou há mais de 2 horas")
    void shouldThrow410IfTooLate() {
        // Aula acabou há 3 horas
        slot.setStartTime(LocalDateTime.now().minusHours(4));
        slot.setEndTime(LocalDateTime.now().minusHours(3));
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class, 
                () -> orchestratorService.joinMeeting(booking.getId(), student));
        
        assertEquals(HttpStatus.GONE, exception.getStatusCode());
        assertTrue(exception.getReason().contains("encerrado"));
    }
}