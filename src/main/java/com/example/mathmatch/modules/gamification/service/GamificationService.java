package com.example.mathmatch.modules.gamification.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.gamification.model.StudentAchievement;
import com.example.mathmatch.modules.gamification.repository.StudentAchievementRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class GamificationService {

    private final BookingRepository bookingRepository;
    private final StudentAchievementRepository studentAchievementRepository;
    private final GamificationBookingProcessor gamificationBookingProcessor;

    @Transactional(readOnly = true)
    public List<StudentAchievement> getStudentAchievements(UUID studentId) {
        return studentAchievementRepository.findAllByStudentIdWithAchievement(studentId);
    }

    /**
     * Processa aulas concluídas por tempo (CONFIRMED + endTime antes de agora),
     * registra checkpoint e avalia concessão de conquistas.
     * Cada item é processado em transação própria via {@link GamificationBookingProcessor}.
     */
    @Transactional(readOnly = true)
    public void processCompletedLessonsBatch(int limit) {
        LocalDateTime now = LocalDateTime.now();
        List<Booking> candidates = bookingRepository.findUnprocessedCompletedBookings(now, limit);
        if (candidates.isEmpty()) {
            return;
        }

        int processed = 0;
        for (var booking : candidates) {
            try {
                gamificationBookingProcessor.processSingleBooking(
                        booking.getId(), booking.getStudent().getId(), now);
                processed++;
            } catch (Exception e) {
                log.warn("⚠️ [GAMIFICATION] Falha ao processar booking {}: {}", booking.getId(), e.getMessage());
            }
        }

        log.info("🏁 [GAMIFICATION] Processadas {}/{} aulas concluídas por tempo.", processed, candidates.size());
    }
}
