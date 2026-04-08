package com.example.mathmatch.modules.gamification.service;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.gamification.model.AchievementCriteriaType;
import com.example.mathmatch.modules.gamification.model.BookingCompletionEvent;
import com.example.mathmatch.modules.gamification.model.StudentAchievement;
import com.example.mathmatch.modules.gamification.repository.AchievementDefinitionRepository;
import com.example.mathmatch.modules.gamification.repository.BookingCompletionEventRepository;
import com.example.mathmatch.modules.gamification.repository.StudentAchievementRepository;
import com.example.mathmatch.modules.student.model.StudentProfile;
import com.example.mathmatch.modules.student.repository.StudentProfileRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Processamento de um único booking de gamificação em transação isolada ({@link Propagation#REQUIRES_NEW}).
 * Fica em bean separado para evitar auto-invocação intra-classe (proxy do Spring não aplica transação)
 * e para satisfazer análise estática (ex.: Sonar java:S2229).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GamificationBookingProcessor {

    private final BookingRepository bookingRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final AchievementDefinitionRepository achievementDefinitionRepository;
    private final StudentAchievementRepository studentAchievementRepository;
    private final BookingCompletionEventRepository bookingCompletionEventRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void processSingleBooking(UUID bookingId, UUID studentId, LocalDateTime now) {
        if (bookingCompletionEventRepository.existsByBookingId(bookingId)) {
            return;
        }
        bookingCompletionEventRepository.save(BookingCompletionEvent.builder().bookingId(bookingId).build());
        evaluateAndGrantAchievements(studentId, now);
    }

    private void evaluateAndGrantAchievements(UUID studentId, LocalDateTime now) {
        StudentProfile student = studentProfileRepository.findById(studentId).orElse(null);
        if (student == null) {
            return;
        }

        long lessons = bookingRepository.countCompletedLessonsByStudent(studentId, now);
        double hours = bookingRepository.sumCompletedHoursByStudent(studentId, now);

        var lessonAchievements = achievementDefinitionRepository
                .findAllByActiveTrueAndCriteriaType(AchievementCriteriaType.LESSONS_COMPLETED);
        for (var def : lessonAchievements) {
            if (lessons >= def.getThreshold()
                    && !studentAchievementRepository.existsByStudentIdAndAchievementId(studentId, def.getId())) {
                studentAchievementRepository.save(StudentAchievement.builder()
                        .student(student)
                        .achievement(def)
                        .build());
            }
        }

        var hourAchievements = achievementDefinitionRepository
                .findAllByActiveTrueAndCriteriaType(AchievementCriteriaType.HOURS_STUDIED);
        for (var def : hourAchievements) {
            if (hours >= def.getThreshold()
                    && !studentAchievementRepository.existsByStudentIdAndAchievementId(studentId, def.getId())) {
                studentAchievementRepository.save(StudentAchievement.builder()
                        .student(student)
                        .achievement(def)
                        .build());
            }
        }
    }
}
