package com.example.mathmatch.modules.payment.repository;

import com.example.mathmatch.modules.payment.model.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    
    @Query("SELECT p FROM Payment p WHERE p.booking.id = :bookingId AND p.status <> 'FAILED'")
    Optional<Payment> findActivePaymentByBookingId(@Param("bookingId") UUID bookingId);
    
    Optional<Payment> findByExternalReference(String externalReference);
}