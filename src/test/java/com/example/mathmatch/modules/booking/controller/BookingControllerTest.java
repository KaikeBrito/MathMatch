package com.example.mathmatch.modules.booking.controller;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.dto.BookingHistoryDTO;
import com.example.mathmatch.modules.booking.dto.BookingResponseDTO;
import com.example.mathmatch.modules.booking.dto.CreateBookingDTO;
import com.example.mathmatch.modules.booking.dto.VideoRoomCredentialsDTO;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.service.BookingService;
import com.example.mathmatch.modules.booking.service.MeetingOrchestratorService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BookingControllerTest {

    @Test
    void getUpcoming_shouldDelegate_andReturn200() {
        BookingService service = mock(BookingService.class);
        MeetingOrchestratorService meeting = mock(MeetingOrchestratorService.class);
        BookingController controller = new BookingController(service, meeting);

        User student = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("s@test.com").password("x").name("S").active(true).build();
        when(service.getUpcomingBookings(eq(student.getId()), eq(1))).thenReturn(List.of());

        var entity = controller.getUpcoming(student, 1);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void createBooking_shouldReturn201() {
        BookingService service = mock(BookingService.class);
        MeetingOrchestratorService meeting = mock(MeetingOrchestratorService.class);
        BookingController controller = new BookingController(service, meeting);

        User student = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("s@test.com").password("x").name("S").active(true).build();

        BookingResponseDTO response = BookingResponseDTO.builder()
                .id(UUID.randomUUID())
                .tutorName("Tutor")
                .studentName("Student")
                .startTime(LocalDateTime.now().plusDays(1))
                .endTime(LocalDateTime.now().plusDays(1).plusHours(1))
                .priceCents(5000)
                .status(BookingStatus.PENDING_PAYMENT)
                .meetingUrl(null)
                .build();
        when(service.createBooking(eq(student.getId()), any(CreateBookingDTO.class))).thenReturn(response);

        var entity = controller.createBooking(student, CreateBookingDTO.builder().slotId(UUID.randomUUID()).tutorId(UUID.randomUUID()).build());
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(entity.getBody()).isEqualTo(response);
    }

    @Test
    void studentHistory_shouldReturn200() {
        BookingService service = mock(BookingService.class);
        MeetingOrchestratorService meeting = mock(MeetingOrchestratorService.class);
        BookingController controller = new BookingController(service, meeting);

        User student = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("s@test.com").password("x").name("S").active(true).build();
        Pageable pageable = PageRequest.of(0, 20);
        Page<BookingResponseDTO> emptyPage = new PageImpl<>(List.of());
        when(service.getStudentBookingHistory(eq(student.getId()), any(Pageable.class)))
                .thenReturn(BookingHistoryDTO.builder().upcoming(emptyPage).history(emptyPage).build());

        var entity = controller.getMyStudentHistory(student, pageable);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void joinMeeting_shouldUseMeetingService_andReturn200() {
        BookingService service = mock(BookingService.class);
        MeetingOrchestratorService meeting = mock(MeetingOrchestratorService.class);
        BookingController controller = new BookingController(service, meeting);

        User student = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("s@test.com").password("x").name("S").active(true).build();
        UUID bookingId = UUID.randomUUID();

        when(meeting.joinMeeting(eq(bookingId), eq(student))).thenReturn(
                VideoRoomCredentialsDTO.builder().wsUrl("wss://x").roomName("r").token("t").build()
        );

        var auth = new UsernamePasswordAuthenticationToken(student, student.getPassword(), student.getAuthorities());
        var entity = controller.joinMeeting(bookingId, auth);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}

