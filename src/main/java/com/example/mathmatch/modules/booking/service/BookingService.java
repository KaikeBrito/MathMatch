package com.example.mathmatch.modules.booking.service;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.booking.dto.BookingHistoryDTO;
import com.example.mathmatch.modules.booking.dto.BookingResponseDTO;
import com.example.mathmatch.modules.booking.dto.CreateBookingDTO;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService {

    private final BookingRepository bookingRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final UserRepository userRepository;

    /**
     * Tenta realizar a reserva de um horário.
     * Utiliza Bloqueio Otimista (@Version no Slot) para prevenir Race Conditions.
     */
    @Transactional
    @CacheEvict(value = "tutor-slots", key = "#request.tutorId")
    public BookingResponseDTO createBooking(UUID studentId, CreateBookingDTO request) {
        
        AvailabilitySlot slot = slotRepository.findById(request.slotId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Horário não encontrado"));

        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Aluno não encontrado"));

        validateBookingRules(slot, student);

        try {
            if (slot.isBooked()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Este horário já foi reservado.");
            }
            
            slot.setBooked(true);
            slotRepository.saveAndFlush(slot); 

            Booking booking = Booking.builder()
                    .student(student)
                    .tutor(slot.getTutor())
                    .slot(slot)
                    .priceAtBookingCents(slot.getTutor().getHourlyRateCents())
                    .status(BookingStatus.PENDING_PAYMENT)
                    .reminderSent(false)
                    .build();

            Booking savedBooking = bookingRepository.save(booking);
            
            log.info("🎫 Reserva criada com sucesso: ID {} | Aluno: {} | Tutor: {}", 
                     savedBooking.getId(), student.getEmail(), slot.getTutor().getUser().getEmail());
            
            return mapToResponse(savedBooking);

        } catch (ObjectOptimisticLockingFailureException e) {
            log.warn("⚔️ Concorrência detectada no Slot ID: {}", slot.getId());
            throw new ResponseStatusException(HttpStatus.CONFLICT, 
                "Ops! Outro aluno finalizou a reserva deste horário milissegundos antes de você.");
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Erro de integridade ao processar reserva.");
        }
    }

    private void validateBookingRules(AvailabilitySlot slot, User student) {
        if (slot.getStartTime().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não é possível agendar uma aula no passado.");
        }

        if (slot.getTutor().getUser().getId().equals(student.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Você não pode agendar uma aula consigo mesmo.");
        }
    }

    @Transactional(readOnly = true)
    public List<BookingResponseDTO> getStudentBookings(UUID studentId) {
        return bookingRepository.findAllByStudentId(studentId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BookingResponseDTO> getUpcomingBookings(UUID studentId, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 5);
        return bookingRepository.findUpcomingConfirmedByStudentId(
                        studentId,
                        LocalDateTime.now(),
                        org.springframework.data.domain.PageRequest.of(0, safeLimit)
                ).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BookingResponseDTO> getTutorBookings(UUID tutorUserId) {
        return bookingRepository.findAllByTutorUserId(tutorUserId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }
    
    /**
     * Retorna o histórico do ALUNO separado em Futuras e Passadas.
     */
    @Transactional(readOnly = true)
    public BookingHistoryDTO getStudentBookingHistory(UUID studentId) {
        LocalDateTime now = LocalDateTime.now();

        List<BookingResponseDTO> upcoming = bookingRepository.findUpcomingByStudentId(studentId, now)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());

        List<BookingResponseDTO> history = bookingRepository.findPastByStudentId(studentId, now)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());

        return BookingHistoryDTO.builder()
                .upcoming(upcoming)
                .history(history)
                .build();
    }

    /**
     * Retorna o histórico do TUTOR separado em Futuras e Passadas.
     */
    @Transactional(readOnly = true)
    public BookingHistoryDTO getTutorBookingHistory(UUID tutorUserId) {
        LocalDateTime now = LocalDateTime.now();

        List<BookingResponseDTO> upcoming = bookingRepository.findUpcomingByTutorUserId(tutorUserId, now)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());

        List<BookingResponseDTO> history = bookingRepository.findPastByTutorUserId(tutorUserId, now)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());

        return BookingHistoryDTO.builder()
                .upcoming(upcoming)
                .history(history)
                .build();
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
                .meetingUrl(booking.getStatus() == BookingStatus.CONFIRMED && booking.getSlot().getEndTime().isAfter(LocalDateTime.now()) ? booking.getMeetingUrl() : null)
                .build();
    }
}