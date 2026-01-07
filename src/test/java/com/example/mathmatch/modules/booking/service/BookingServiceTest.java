package com.example.mathmatch.modules.booking.service;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.dto.BookingResponseDTO;
import com.example.mathmatch.modules.booking.dto.CreateBookingDTO;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository; 
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock 
    private BookingRepository bookingRepository;
    
    @Mock
    private AvailabilitySlotRepository slotRepository;

    @InjectMocks 
    private BookingService bookingService;

    @Test
    @DisplayName("Segurança: Deve esconder link se status não for CONFIRMED")
    void shouldHideLinkIfNotConfirmed() {
        UUID studentId = UUID.randomUUID();
        String secretLink = "https://meet.jit.si/segredo";

        User user = User.builder().name("Teste").build();
        TutorProfile tutor = TutorProfile.builder().user(user).build();
        AvailabilitySlot slot = new AvailabilitySlot();

        Booking pendingBooking = Booking.builder()
                .student(User.builder().name("Aluno").build())
                .tutor(tutor)
                .slot(slot)
                .status(BookingStatus.PENDING_PAYMENT) 
                .meetingUrl(secretLink) 
                .build();

        when(bookingRepository.findAllByStudentId(studentId))
                .thenReturn(List.of(pendingBooking));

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

        Booking confirmedBooking = Booking.builder()
                .student(User.builder().name("Aluno").build())
                .tutor(tutor)
                .slot(slot)
                .status(BookingStatus.CONFIRMED) 
                .meetingUrl(secretLink)
                .build();

        when(bookingRepository.findAllByStudentId(studentId))
                .thenReturn(List.of(confirmedBooking));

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

        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setBooked(true);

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

        User tutorUser = User.builder().id(userId).build();
        TutorProfile tutor = TutorProfile.builder().user(tutorUser).build();
        tutor.setId(userId);
        
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setBooked(false);
        slot.setTutor(tutor);

        when(slotRepository.findById(slotId)).thenReturn(Optional.of(slot));

        assertThrows(ResponseStatusException.class, () -> {
            bookingService.createBooking(userId, request);
        });
    }
}