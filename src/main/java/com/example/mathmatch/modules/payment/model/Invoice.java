package com.example.mathmatch.modules.payment.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import com.example.mathmatch.modules.payment.enums.InvoiceStatus;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "invoices")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    private String externalInvoiceNumber;

    private String pdfUrl;

    @Enumerated(EnumType.STRING)
    private InvoiceStatus status; 

    @Column(nullable = false)
    private Integer amountCents; 

    @CreationTimestamp
    private LocalDateTime createdAt;
    
}