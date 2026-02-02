package com.example.mathmatch.modules.booking.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.dto.BookingHistoryDTO;
import com.example.mathmatch.modules.booking.dto.BookingResponseDTO;
import com.example.mathmatch.modules.booking.dto.CreateBookingDTO;
import com.example.mathmatch.modules.booking.service.BookingService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService service;

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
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
    
    /**
     * Busca o histórico do ALUNO (Dashboard).
     * Retorna objeto separado em { "upcoming": [], "past": [] }
     */
    @GetMapping("/student/history")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<BookingHistoryDTO> getMyStudentHistory(
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(service.getStudentBookingHistory(user.getId()));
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
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(service.getTutorBookingHistory(user.getId()));
    }
}