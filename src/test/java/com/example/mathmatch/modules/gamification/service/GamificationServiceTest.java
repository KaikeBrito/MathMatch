package com.example.mathmatch.modules.gamification.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.gamification.repository.StudentAchievementRepository;

@ExtendWith(MockitoExtension.class)
class GamificationServiceTest {

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private StudentAchievementRepository studentAchievementRepository;
    @Mock
    private GamificationBookingProcessor gamificationBookingProcessor;

    @InjectMocks
    private GamificationService service;

    @Test
    @DisplayName("Batch: não deve processar quando não houver candidatos")
    void shouldDoNothingWhenNoCandidates() {
        when(bookingRepository.findUnprocessedCompletedBookings(any(LocalDateTime.class), anyInt()))
                .thenReturn(List.of());

        service.processCompletedLessonsBatch(200);

        verify(gamificationBookingProcessor, never()).processSingleBooking(any(), any(), any());
    }

    @Test
    @DisplayName("Batch: delega cada booking ao processor em transação isolada")
    void shouldDelegateEachBookingToProcessor() {
        UUID studentId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        Booking booking = Booking.builder()
                .id(bookingId)
                .student(User.builder().id(studentId).build())
                .build();

        when(bookingRepository.findUnprocessedCompletedBookings(any(LocalDateTime.class), eq(50)))
                .thenReturn(List.of(booking));

        service.processCompletedLessonsBatch(50);

        verify(gamificationBookingProcessor).processSingleBooking(eq(bookingId), eq(studentId), any(LocalDateTime.class));
    }
}
