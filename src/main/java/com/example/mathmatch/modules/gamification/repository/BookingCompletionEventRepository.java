package com.example.mathmatch.modules.gamification.repository;

import com.example.mathmatch.modules.gamification.model.BookingCompletionEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface BookingCompletionEventRepository extends JpaRepository<BookingCompletionEvent, UUID> {
    boolean existsByBookingId(UUID bookingId);
}

