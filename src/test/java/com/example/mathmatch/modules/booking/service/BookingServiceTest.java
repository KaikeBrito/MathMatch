package com.example.mathmatch.modules.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.booking.dto.BookingHistoryDTO;
import com.example.mathmatch.modules.booking.dto.BookingResponseDTO;
import com.example.mathmatch.modules.booking.dto.CreateBookingDTO;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private AvailabilitySlotRepository slotRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks
    private BookingService bookingService;

    @Test
    @DisplayName("Deve criar reserva com sucesso se horário estiver livre")
    void shouldCreateBookingSuccessfully() {
        UUID studentId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        User student = User.builder().id(studentId).email("student@test.com").build();
        User tutorUser = User.builder().id(UUID.randomUUID()).email("tutor@test.com").build();
        TutorProfile tutor = TutorProfile.builder().user(tutorUser).hourlyRateCents(5000).build();
        CreateBookingDTO request = new CreateBookingDTO(slotId, studentId);

        AvailabilitySlot slot = AvailabilitySlot.builder()
                .id(slotId)
                .startTime(LocalDateTime.now().plusDays(1))
                .endTime(LocalDateTime.now().plusDays(1).plusHours(1))
                .isBooked(false)
                .tutor(tutor)
                .build();

        when(slotRepository.findById(slotId)).thenReturn(Optional.of(slot));
        when(userRepository.findById(studentId)).thenReturn(Optional.of(student));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(i -> i.getArgument(0));

        BookingResponseDTO response = bookingService.createBooking(studentId, request);

        assertNotNull(response);
        assertEquals(BookingStatus.PENDING_PAYMENT, response.status());
        verify(slotRepository).saveAndFlush(slot);
    }

    @Test
    @DisplayName("Segurança: Deve esconder link se status não for CONFIRMED")
    void shouldHideLinkIfNotConfirmed() {
        UUID studentId = UUID.randomUUID();
        String secretLink = "https://meet.jit.si/segredo";

        User user = User.builder().name("Teste").build();
        TutorProfile tutor = TutorProfile.builder().user(user).build();
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now());
        slot.setEndTime(LocalDateTime.now().plusHours(1));

        Booking pendingBooking = Booking.builder()
                .id(UUID.randomUUID())
                .student(User.builder().name("Aluno").build())
                .tutor(tutor)
                .slot(slot)
                .priceAtBookingCents(1000)
                .status(BookingStatus.PENDING_PAYMENT) 
                .meetingUrl(secretLink) 
                .build();

        when(bookingRepository.findAllByStudentId(studentId)).thenReturn(List.of(pendingBooking));

        List<BookingResponseDTO> responses = bookingService.getStudentBookings(studentId);

        assertFalse(responses.isEmpty());
        BookingResponseDTO dto = responses.get(0);
        assertNull(dto.meetingUrl(), "O link deve ser NULO para o frontend se não estiver pago");
    }

    @Test
    @DisplayName("Deve mostrar link se status for CONFIRMED")
    void shouldShowLinkIfConfirmed() {
        UUID studentId = UUID.randomUUID();
        String secretLink = "https://meet.jit.si/segredo";

        User user = User.builder().name("Teste").build();
        TutorProfile tutor = TutorProfile.builder().user(user).build();
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now());
        slot.setEndTime(LocalDateTime.now().plusHours(1));

        Booking confirmedBooking = Booking.builder()
                .id(UUID.randomUUID())
                .student(User.builder().name("Aluno").build())
                .tutor(tutor)
                .slot(slot)
                .priceAtBookingCents(1000)
                .status(BookingStatus.CONFIRMED) 
                .meetingUrl(secretLink)
                .build();

        when(bookingRepository.findAllByStudentId(studentId)).thenReturn(List.of(confirmedBooking));

        List<BookingResponseDTO> responses = bookingService.getStudentBookings(studentId);

        assertEquals(secretLink, responses.get(0).meetingUrl(), "O link deve aparecer se estiver pago");
    }
    
    @Test
    @DisplayName("Erro: Não deve reservar horário já ocupado")
    void shouldFailIfSlotIsBooked() {
        UUID studentId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
       
        User tutorUser = User.builder().id(UUID.randomUUID()).build();
        TutorProfile tutor = TutorProfile.builder().user(tutorUser).build();
        
        CreateBookingDTO request = new CreateBookingDTO(slotId, tutorUser.getId());

        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now().plusDays(1));
        slot.setBooked(true);
        slot.setTutor(tutor);

        User student = User.builder().id(studentId).build();
        when(userRepository.findById(studentId)).thenReturn(Optional.of(student));
        when(slotRepository.findById(slotId)).thenReturn(Optional.of(slot));

        assertThrows(ResponseStatusException.class, () -> {
            bookingService.createBooking(studentId, request);
        });
    }

    @Test
    @DisplayName("Erro: Aluno não pode agendar aula consigo mesmo")
    void shouldFailIfStudentIsTheTutor() {
        UUID userId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();

        User user = User.builder().id(userId).build(); // Mesmo ID
        TutorProfile tutor = TutorProfile.builder().user(user).build();
        
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now().plusDays(1));
        slot.setBooked(false);
        slot.setTutor(tutor);

        CreateBookingDTO request = new CreateBookingDTO(slotId, userId);

        when(slotRepository.findById(slotId)).thenReturn(Optional.of(slot));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        assertThrows(ResponseStatusException.class, () -> {
            bookingService.createBooking(userId, request);
        });
    }

    @Test
    @DisplayName("Histórico do aluno: upcoming e passadas paginados")
    void shouldReturnStudentBookingHistoryWithPages() {
        UUID studentId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 20);
        User tutorUser = User.builder().name("Prof").build();
        TutorProfile tutor = TutorProfile.builder().user(tutorUser).build();
        AvailabilitySlot slot = AvailabilitySlot.builder()
                .startTime(LocalDateTime.now().plusDays(1))
                .endTime(LocalDateTime.now().plusDays(1).plusHours(1))
                .tutor(tutor)
                .build();
        Booking upcoming = Booking.builder()
                .id(UUID.randomUUID())
                .student(User.builder().name("Aluno").build())
                .tutor(tutor)
                .slot(slot)
                .priceAtBookingCents(5000)
                .status(BookingStatus.PENDING_PAYMENT)
                .build();

        Page<Booking> upcomingPage = new PageImpl<>(List.of(upcoming));
        Page<Booking> pastPage = new PageImpl<>(List.of());
        when(bookingRepository.findUpcomingByStudentId(eq(studentId), any(LocalDateTime.class), eq(pageable)))
                .thenReturn(upcomingPage);
        when(bookingRepository.findPastByStudentId(eq(studentId), any(LocalDateTime.class), eq(pageable)))
                .thenReturn(pastPage);

        BookingHistoryDTO dto = bookingService.getStudentBookingHistory(studentId, pageable);

        assertEquals(1, dto.upcoming().getTotalElements());
        assertEquals(0, dto.history().getTotalElements());
    }

    @Test
    @DisplayName("Histórico do tutor: upcoming e passadas paginados")
    void shouldReturnTutorBookingHistoryWithPages() {
        UUID tutorUserId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(1, 10);
        User tutorUser = User.builder().id(tutorUserId).name("Prof").build();
        TutorProfile tutor = TutorProfile.builder().id(tutorUserId).user(tutorUser).build();
        AvailabilitySlot slot = AvailabilitySlot.builder()
                .startTime(LocalDateTime.now().minusDays(1))
                .endTime(LocalDateTime.now().minusDays(1).plusHours(1))
                .tutor(tutor)
                .build();
        Booking past = Booking.builder()
                .id(UUID.randomUUID())
                .student(User.builder().name("Aluno").build())
                .tutor(tutor)
                .slot(slot)
                .priceAtBookingCents(3000)
                .status(BookingStatus.CONFIRMED)
                .meetingUrl("https://meet")
                .build();

        Page<Booking> upcomingPage = new PageImpl<>(List.of());
        Page<Booking> pastPage = new PageImpl<>(List.of(past));
        when(bookingRepository.findUpcomingByTutorUserId(eq(tutorUserId), any(LocalDateTime.class), eq(pageable)))
                .thenReturn(upcomingPage);
        when(bookingRepository.findPastByTutorUserId(eq(tutorUserId), any(LocalDateTime.class), eq(pageable)))
                .thenReturn(pastPage);

        BookingHistoryDTO dto = bookingService.getTutorBookingHistory(tutorUserId, pageable);

        assertEquals(0, dto.upcoming().getTotalElements());
        assertEquals(1, dto.history().getTotalElements());
    }
}