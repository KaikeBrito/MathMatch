package com.example.mathmatch.modules.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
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
        CreateBookingDTO request = new CreateBookingDTO();
        request.setSlotId(slotId);

        User student = User.builder().id(studentId).email("student@test.com").build();
        User tutorUser = User.builder().id(UUID.randomUUID()).email("tutor@test.com").build();
        TutorProfile tutor = TutorProfile.builder().user(tutorUser).hourlyRateCents(5000).build();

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
        assertEquals(BookingStatus.PENDING_PAYMENT, response.getStatus());
        verify(slotRepository).saveAndFlush(slot); // Verifica se marcou como booked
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
        assertNull(dto.getMeetingUrl(), "O link deve ser NULO para o frontend se não estiver pago");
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

        assertEquals(secretLink, responses.get(0).getMeetingUrl(), "O link deve aparecer se estiver pago");
    }
    
    @Test
    @DisplayName("Erro: Não deve reservar horário já ocupado")
    void shouldFailIfSlotIsBooked() {
        UUID studentId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        CreateBookingDTO request = new CreateBookingDTO();
        request.setSlotId(slotId);

        User tutorUser = User.builder().id(UUID.randomUUID()).build();
        TutorProfile tutor = TutorProfile.builder().user(tutorUser).build();
        
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now().plusDays(1));
        slot.setBooked(true); // JÁ OCUPADO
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
        CreateBookingDTO request = new CreateBookingDTO();
        request.setSlotId(slotId);

        User user = User.builder().id(userId).build(); // Mesmo ID
        TutorProfile tutor = TutorProfile.builder().user(user).build();
        
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now().plusDays(1));
        slot.setBooked(false);
        slot.setTutor(tutor);

        when(slotRepository.findById(slotId)).thenReturn(Optional.of(slot));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        assertThrows(ResponseStatusException.class, () -> {
            bookingService.createBooking(userId, request);
        });
    }
}