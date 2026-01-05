package com.example.mathmatch.modules.booking.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.notifications.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BookingReminderService {

    private final BookingRepository bookingRepository;
    private final NotificationService notificationService;

    @Scheduled(fixedRate = 60000)
    @Transactional(readOnly = true)
    public void sendReminders() {
        LocalDateTime now = LocalDateTime.now();
        
        LocalDateTime windowStart = now.plusMinutes(15);
        LocalDateTime windowEnd = now.plusMinutes(16);

        List<Booking> upcomingBookings = bookingRepository.findAllByStatusAndSlotStartTimeBetween(
                BookingStatus.CONFIRMED, windowStart, windowEnd
        );

        if (!upcomingBookings.isEmpty()) {
            System.out.println("⏰ Enviando lembretes para " + upcomingBookings.size() + " aulas.");
            
            for (Booking booking : upcomingBookings) {
                notificationService.sendClassReminder(
                        booking.getStudent().getEmail(),
                        booking.getStudent().getName(),
                        booking.getMeetingUrl()
                );
            }
        }
    }
}