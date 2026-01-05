package com.example.mathmatch.modules.booking.controller;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.dto.BookingResponseDTO;
import com.example.mathmatch.modules.booking.dto.CreateBookingDTO;
import com.example.mathmatch.modules.booking.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    @GetMapping("/tutor")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<List<BookingResponseDTO>> getMyScheduleAsTutor(
            @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(service.getTutorBookings(user.getId()));
    }
}