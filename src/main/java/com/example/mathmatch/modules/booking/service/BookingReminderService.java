package com.example.mathmatch.modules.booking.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingReminderService {

    private final BookingRepository bookingRepository;
    private final NotificationService notificationService;

    /**
     * Verifica a cada 1 minuto se existem aulas começando nos próximos 20 minutos
     * que AINDA NÃO tiveram lembrete enviado.
     */
    @Scheduled(fixedRate = 60000)
    @SchedulerLock(name = "booking_reminder", lockAtMostFor = "1m", lockAtLeastFor = "30s")
    @Transactional
    public void sendReminders() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime windowEnd = now.plusMinutes(20);

        List<Booking> upcomingBookings = bookingRepository.findAllByStatusAndSlotStartTimeBetweenAndReminderSentFalse(
                BookingStatus.CONFIRMED, now, windowEnd
        );

        if (upcomingBookings.isEmpty()) return;

        log.info("⏰ [LEMBRETES] Enviando notificações para {} aulas iminentes.", upcomingBookings.size());

        for (Booking booking : upcomingBookings) {
            try {
                notificationService.sendClassReminder(
                        booking.getStudent().getEmail(),
                        booking.getStudent().getName(),
                        booking.getMeetingUrl()
                );
                
                booking.setReminderSent(true);
                bookingRepository.save(booking);
                
                log.debug("✅ Lembrete enviado e marcado para Booking ID: {}", booking.getId());

            } catch (Exception e) {
                log.error("🔥 Falha crítica ao enviar lembrete para Booking ID: {}", booking.getId(), e);
            }
        }
    }
}