package com.example.mathmatch.modules.payment.repository;

import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.student.dto.StudentPaymentHistoryItemDTO;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    
    @Query("SELECT p FROM Payment p WHERE p.booking.id = :bookingId AND p.status <> 'FAILED'")
    Optional<Payment> findActivePaymentByBookingId(@Param("bookingId") UUID bookingId);
    
    Optional<Payment> findByExternalReference(String externalReference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :id")
    Optional<Payment> findByIdWithLock(@Param("id") UUID id);

    @Query("SELECT new com.example.mathmatch.modules.student.dto.StudentPaymentHistoryItemDTO(" +
            "p.id, b.id, tu.name, p.method, p.grossAmountCents, p.status, p.createdAt" +
            ") " +
            "FROM Payment p " +
            "JOIN p.booking b " +
            "JOIN b.tutor t " +
            "JOIN t.user tu " +
            "WHERE b.student.id = :studentId " +
            "ORDER BY p.createdAt DESC")
    List<StudentPaymentHistoryItemDTO> findStudentPaymentHistory(@Param("studentId") UUID studentId, Pageable pageable);
}