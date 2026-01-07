package com.example.mathmatch.modules.booking.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.notifications.NotificationService; // <--- NOVO IMPORT
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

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

    @Scheduled(fixedRate = 300000)
    @Transactional
    public void releaseExpiredBookings() {
        LocalDateTime expirationTime = LocalDateTime.now().minusMinutes(15);
        
        List<Booking> expiredBookings = bookingRepository.findAllByStatusAndCreatedAtBefore(
                BookingStatus.PENDING_PAYMENT, expirationTime
        );

        if (expiredBookings.isEmpty()) return;

        log.info("🧹 [CLEANUP] Iniciando limpeza: Cancelando {} reservas expiradas.", expiredBookings.size());

        for (Booking booking : expiredBookings) {
            log.debug("🗑️ Cancelando reserva expirada ID: {}", booking.getId());
            
            try {
                notificationService.sendBookingCancellation(
                    booking.getStudent().getEmail(),
                    booking.getStudent().getName()
                );
            } catch (Exception e) {
                log.error("🔥 Falha ao enviar email de cancelamento para ID: {}", booking.getId(), e);
            }

            booking.setStatus(BookingStatus.CANCELED_BY_SYSTEM);
            
            AvailabilitySlot slot = booking.getSlot();
            slot.setBooked(false);
            
            slotRepository.save(slot);
        }
        bookingRepository.saveAll(expiredBookings);
    }
}