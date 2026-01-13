package com.example.mathmatch.modules.payment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.mathmatch.modules.payment.enums.InvoiceStatus;
import com.example.mathmatch.modules.payment.model.Invoice;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {
    
    Optional<Invoice> findByPaymentId(UUID paymentId);
    
    List<Invoice> findByStatus(InvoiceStatus status);
}