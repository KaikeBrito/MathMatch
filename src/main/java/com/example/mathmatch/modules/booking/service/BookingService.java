package com.example.mathmatch.modules.booking.service;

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
import lombok.RequiredArgsConstructor;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final UserRepository userRepository;

    /**
     * Tenta realizar a reserva de um horário.
     * Este método é ATÔMICO. Ou tudo acontece, ou nada acontece.
     */
    @Transactional
    public BookingResponseDTO createBooking(UUID studentId, CreateBookingDTO request) {
        AvailabilitySlot slot = slotRepository.findById(request.getSlotId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Horário não encontrado"));

        if (slot.isBooked()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Este horário já foi reservado por outro aluno.");
        }

        if (slot.getTutor().getUserId().equals(studentId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Você não pode agendar uma aula consigo mesmo.");
        }

        User student = userRepository.getReferenceById(studentId);
        TutorProfile tutor = slot.getTutor();

        try {
            slot.setBooked(true);
            
            slotRepository.saveAndFlush(slot); 

            Booking booking = Booking.builder()
                    .student(student)
                    .tutor(tutor)
                    .slot(slot)
                    .priceAtBookingCents(tutor.getHourlyRateCents())
                    .status(BookingStatus.PENDING_PAYMENT) 
                    .build();

            Booking savedBooking = bookingRepository.save(booking);
            
            return mapToResponse(savedBooking);

        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, 
                "Ops! Tarde demais. Outro aluno concluiu a reserva deste horário agorinha.");
        }
    }

    @Transactional(readOnly = true)
    public List<BookingResponseDTO> getStudentBookings(UUID studentId) {
        return bookingRepository.findAllByStudentId(studentId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookingResponseDTO> getTutorBookings(UUID tutorUserId) {
        return bookingRepository.findAllByTutorId(tutorUserId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }
    
    private BookingResponseDTO mapToResponse(Booking booking) {
        return BookingResponseDTO.builder()
                .id(booking.getId())
                .tutorName(booking.getTutor().getUser().getName())
                .studentName(booking.getStudent().getName())
                .startTime(booking.getSlot().getStartTime())
                .endTime(booking.getSlot().getEndTime())
                .priceCents(booking.getPriceAtBookingCents())
                .status(booking.getStatus())
                .build();
    }
}