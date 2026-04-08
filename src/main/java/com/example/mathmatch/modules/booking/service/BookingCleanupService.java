package com.example.mathmatch.modules.booking.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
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
public class BookingCleanupService {

    private final BookingRepository bookingRepository;
    private final AvailabilitySlotRepository slotRepository;
    private final NotificationService notificationService;

    /**
     * Roda a cada 5 minutos.
     * Cancela reservas que ficaram PENDING_PAYMENT por mais de 15 minutos.
     */
    @Scheduled(fixedRate = 300000) 
    @SchedulerLock(name = "booking_cleanup", lockAtMostFor = "5m", lockAtLeastFor = "1m")
    @Transactional
    public void releaseExpiredBookings() {
        LocalDateTime expirationTime = LocalDateTime.now().minusMinutes(15);
        
        List<Booking> expiredBookings = bookingRepository.findAllByStatusAndCreatedAtBefore(
                BookingStatus.PENDING_PAYMENT, expirationTime
        );

        if (expiredBookings.isEmpty()) return;

        log.info("🧹 [CLEANUP] Encontradas {} reservas expiradas para limpeza.", expiredBookings.size());

        for (Booking booking : expiredBookings) {
            cancelBooking(booking);
        }
    }

    private void cancelBooking(Booking booking) {
        log.info("🚫 Cancelando reserva expirada ID: {}", booking.getId());
        
        booking.setStatus(BookingStatus.CANCELED_BY_SYSTEM);
        
        AvailabilitySlot slot = booking.getSlot();
        if (slot != null) {
            slot.setBooked(false);
            slotRepository.save(slot);
        }
        
        bookingRepository.save(booking);

        try {
            notificationService.sendBookingCancellation(
                booking.getStudent().getEmail(),
                booking.getStudent().getName()
            );
        } catch (Exception e) {
            log.error("⚠️ Erro ao notificar cancelamento para booking {}: {}", booking.getId(), e.getMessage());
        }
    }
}