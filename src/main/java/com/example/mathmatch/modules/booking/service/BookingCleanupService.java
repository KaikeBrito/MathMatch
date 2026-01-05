package com.example.mathmatch.modules.booking.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BookingCleanupService {

    private final BookingRepository bookingRepository;
    private final AvailabilitySlotRepository slotRepository;

    @Scheduled(fixedRate = 300000)
    @Transactional
    public void releaseExpiredBookings() {
        LocalDateTime expirationTime = LocalDateTime.now().minusMinutes(15);
        
        List<Booking> expiredBookings = bookingRepository.findAllByStatusAndCreatedAtBefore(
                BookingStatus.PENDING_PAYMENT, expirationTime
        );

        if (expiredBookings.isEmpty()) return;

        System.out.println("🧹 Limpeza: Cancelando " + expiredBookings.size() + " reservas expiradas.");

        for (Booking booking : expiredBookings) {
            booking.setStatus(BookingStatus.CANCELED_BY_SYSTEM);
            
            AvailabilitySlot slot = booking.getSlot();
            slot.setBooked(false);
            
            slotRepository.save(slot);
        }
        bookingRepository.saveAll(expiredBookings);
    }
}