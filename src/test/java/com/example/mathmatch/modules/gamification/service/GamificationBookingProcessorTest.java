package com.example.mathmatch.modules.gamification.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.gamification.model.AchievementCriteriaType;
import com.example.mathmatch.modules.gamification.model.AchievementDefinition;
import com.example.mathmatch.modules.gamification.model.BookingCompletionEvent;
import com.example.mathmatch.modules.gamification.repository.AchievementDefinitionRepository;
import com.example.mathmatch.modules.gamification.repository.BookingCompletionEventRepository;
import com.example.mathmatch.modules.gamification.repository.StudentAchievementRepository;
import com.example.mathmatch.modules.student.model.StudentProfile;
import com.example.mathmatch.modules.student.repository.StudentProfileRepository;

@ExtendWith(MockitoExtension.class)
class GamificationBookingProcessorTest {

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private StudentProfileRepository studentProfileRepository;
    @Mock
    private AchievementDefinitionRepository achievementDefinitionRepository;
    @Mock
    private StudentAchievementRepository studentAchievementRepository;
    @Mock
    private BookingCompletionEventRepository bookingCompletionEventRepository;

    @InjectMocks
    private GamificationBookingProcessor processor;

    @Test
    @DisplayName("Não persiste nada se checkpoint já existir")
    void shouldSkipWhenCheckpointExists() {
        UUID bookingId = UUID.randomUUID();
        when(bookingCompletionEventRepository.existsByBookingId(bookingId)).thenReturn(true);

        processor.processSingleBooking(bookingId, UUID.randomUUID(), LocalDateTime.now());

        verify(bookingCompletionEventRepository, never()).save(any(BookingCompletionEvent.class));
    }

    @Test
    @DisplayName("Checkpoint e concessão de conquistas quando thresholds forem atingidos")
    void shouldCheckpointAndGrantAchievements() {
        UUID studentId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now();

        when(bookingCompletionEventRepository.existsByBookingId(bookingId)).thenReturn(false);
        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.of(
                StudentProfile.builder().user(User.builder().id(studentId).build()).build()));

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

        processor.processSingleBooking(bookingId, studentId, now);

        verify(bookingCompletionEventRepository, times(1)).save(any(BookingCompletionEvent.class));
        verify(studentAchievementRepository, times(2)).save(any());
    }
}
