package com.example.mathmatch.modules.booking.controller;

import java.util.List;
import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.mathmatch.config.security.RateLimit;
import com.example.mathmatch.modules.auth.model.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.example.mathmatch.modules.booking.dto.BookingHistoryDTO;
import com.example.mathmatch.modules.booking.dto.BookingResponseDTO;
import com.example.mathmatch.modules.booking.dto.CreateBookingDTO;
import com.example.mathmatch.modules.booking.dto.VideoRoomCredentialsDTO;
import com.example.mathmatch.modules.booking.service.BookingService;
import com.example.mathmatch.modules.booking.service.MeetingOrchestratorService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
@Tag(name = "Bookings", description = "Agendamento de aulas, histórico e acesso à sala de vídeo")
public class BookingController {

    private final BookingService service;
    private final MeetingOrchestratorService meetingOrchestratorService;
    
    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    @RateLimit(requests = 5, windowInSeconds = 60)
    public ResponseEntity<BookingResponseDTO> createBooking(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid CreateBookingDTO request
    ) {
        BookingResponseDTO response = service.createBooking(user.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/student")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<List<BookingResponseDTO>> getMyBookingsAsStudent(
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(service.getStudentBookings(user.getId()));
    }

    @GetMapping("/upcoming")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<List<BookingResponseDTO>> getUpcoming(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "1") int limit
    ) {
        return ResponseEntity.ok(service.getUpcomingBookings(user.getId(), limit));
    }
    
    /**
     * Busca o histórico do ALUNO (Dashboard).
     * Retorna objeto separado em { "upcoming": [], "past": [] }
     */
    @GetMapping("/student/history")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<BookingHistoryDTO> getMyStudentHistory(
            @AuthenticationPrincipal User user,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(service.getStudentBookingHistory(user.getId(), pageable));
    }

    @GetMapping("/tutor")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<List<BookingResponseDTO>> getMyScheduleAsTutor(
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(service.getTutorBookings(user.getId()));
    }
    
    /**
     * Busca o histórico do TUTOR (Agenda).
     * Retorna objeto separado em { "upcoming": [], "past": [] }
     */
    @GetMapping("/tutor/history")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<BookingHistoryDTO> getMyTutorHistory(
            @AuthenticationPrincipal User user,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(service.getTutorBookingHistory(user.getId(), pageable));
    }
    
    @GetMapping("/{id}/join")
    @RateLimit(requests = 10, windowInSeconds = 60)
    public ResponseEntity<VideoRoomCredentialsDTO> joinMeeting(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        User currentUser = (User) authentication.getPrincipal();
        VideoRoomCredentialsDTO credentials = meetingOrchestratorService.joinMeeting(id, currentUser);
        return ResponseEntity.ok(credentials);
    }
}