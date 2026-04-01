package com.example.mathmatch.modules.booking.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BookingServiceUpcomingBookingsTest {

    @Test
    void getUpcomingBookings_shouldClampLimitTo5() {
        BookingRepository bookingRepository = mock(BookingRepository.class);
        AvailabilitySlotRepository slotRepository = mock(AvailabilitySlotRepository.class);
        UserRepository userRepository = mock(UserRepository.class);

        BookingService service = new BookingService(bookingRepository, slotRepository, userRepository);

        UUID studentId = UUID.randomUUID();
        when(bookingRepository.findUpcomingConfirmedByStudentId(eq(studentId), any(LocalDateTime.class), any()))
                .thenReturn(List.of());

        service.getUpcomingBookings(studentId, 999);

        ArgumentCaptor<org.springframework.data.domain.Pageable> pageableCaptor =
                ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        org.mockito.Mockito.verify(bookingRepository).findUpcomingConfirmedByStudentId(
                eq(studentId),
                any(LocalDateTime.class),
                pageableCaptor.capture()
        );
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(5);
    }
}

