package com.example.mathmatch.modules.gamification.service;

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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class GamificationService {

    private final BookingRepository bookingRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final AchievementDefinitionRepository achievementDefinitionRepository;
    private final StudentAchievementRepository studentAchievementRepository;
    private final BookingCompletionEventRepository bookingCompletionEventRepository;

    @Transactional(readOnly = true)
    public List<StudentAchievement> getStudentAchievements(UUID studentId) {
        return studentAchievementRepository.findAllByStudentIdWithAchievement(studentId);
    }

    /**
     * Processa aulas concluídas por tempo (CONFIRMED + endTime < now),
     * registra checkpoint e avalia concessão de conquistas.
     *
     * A execução agendada fica em {@link GamificationScheduler} (desabilitada em testes).
     */
    @Transactional(readOnly = true)
    public void processCompletedLessonsBatch(int limit) {
        LocalDateTime now = LocalDateTime.now();
        List<com.example.mathmatch.modules.booking.model.Booking> candidates =
                bookingRepository.findUnprocessedCompletedBookings(now, limit);
        if (candidates.isEmpty()) return;

        int processed = 0;
        for (var booking : candidates) {
            try {
                processSingleBooking(booking.getId(), booking.getStudent().getId(), now);
                processed++;
            } catch (Exception e) {
                log.warn("⚠️ [GAMIFICATION] Falha ao processar booking {}: {}", booking.getId(), e.getMessage());
            }
        }

        log.info("🏁 [GAMIFICATION] Processadas {}/{} aulas concluídas por tempo.", processed, candidates.size());
    }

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
            // Perfil do aluno pode não existir em bases antigas; será criado ao acessar dashboard/subjects.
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

