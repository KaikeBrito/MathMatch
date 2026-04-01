package com.example.mathmatch.modules.gamification.service;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.gamification.model.AchievementCriteriaType;
import com.example.mathmatch.modules.gamification.model.AchievementDefinition;
import com.example.mathmatch.modules.gamification.model.BookingCompletionEvent;
import com.example.mathmatch.modules.gamification.repository.AchievementDefinitionRepository;
import com.example.mathmatch.modules.gamification.repository.BookingCompletionEventRepository;
import com.example.mathmatch.modules.gamification.repository.StudentAchievementRepository;
import com.example.mathmatch.modules.student.model.StudentProfile;
import com.example.mathmatch.modules.student.repository.StudentProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GamificationServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private AchievementDefinitionRepository achievementDefinitionRepository;
    @Mock private StudentAchievementRepository studentAchievementRepository;
    @Mock private BookingCompletionEventRepository bookingCompletionEventRepository;

    @InjectMocks
    private GamificationService service;

    @Test
    @DisplayName("Batch: não deve processar quando não houver candidatos")
    void shouldDoNothingWhenNoCandidates() {
        when(bookingRepository.findUnprocessedCompletedBookings(any(LocalDateTime.class), anyInt()))
                .thenReturn(List.of());

        service.processCompletedLessonsBatch(200);

        verify(bookingCompletionEventRepository, never()).save(any(BookingCompletionEvent.class));
        verify(studentAchievementRepository, never()).save(any());
    }

    @Test
    @DisplayName("Batch: deve criar checkpoint e conceder conquistas quando thresholds forem atingidos")
    void shouldCheckpointAndGrantAchievements() {
        UUID studentId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        Booking booking = Booking.builder()
                .id(bookingId)
                .student(User.builder().id(studentId).build())
                .build();

        when(bookingRepository.findUnprocessedCompletedBookings(any(LocalDateTime.class), eq(50)))
                .thenReturn(List.of(booking));
        when(bookingCompletionEventRepository.existsByBookingId(bookingId)).thenReturn(false);
        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.of(
                StudentProfile.builder().user(User.builder().id(studentId).build()).build()
        ));

        when(bookingRepository.countCompletedLessonsByStudent(eq(studentId), any(LocalDateTime.class))).thenReturn(5L);
        when(bookingRepository.sumCompletedHoursByStudent(eq(studentId), any(LocalDateTime.class))).thenReturn(10.0);

        AchievementDefinition defLessons = AchievementDefinition.builder()
                .id(UUID.randomUUID())
                .criteriaType(AchievementCriteriaType.LESSONS_COMPLETED)
                .threshold(5)
                .active(true)
                .build();
        AchievementDefinition defHours = AchievementDefinition.builder()
                .id(UUID.randomUUID())
                .criteriaType(AchievementCriteriaType.HOURS_STUDIED)
                .threshold(10)
                .active(true)
                .build();

        when(achievementDefinitionRepository.findAllByActiveTrueAndCriteriaType(AchievementCriteriaType.LESSONS_COMPLETED))
                .thenReturn(List.of(defLessons));
        when(achievementDefinitionRepository.findAllByActiveTrueAndCriteriaType(AchievementCriteriaType.HOURS_STUDIED))
                .thenReturn(List.of(defHours));

        when(studentAchievementRepository.existsByStudentIdAndAchievementId(eq(studentId), any(UUID.class)))
                .thenReturn(false);

        service.processCompletedLessonsBatch(50);

        verify(bookingCompletionEventRepository, times(1)).save(any(BookingCompletionEvent.class));
        verify(studentAchievementRepository, times(2)).save(any());
    }
}

