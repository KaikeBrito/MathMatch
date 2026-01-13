package com.example.mathmatch.modules.payment.model;

import com.example.mathmatch.modules.tutor.model.TutorProfile;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "bank_accounts")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BankAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne
    @JoinColumn(name = "tutor_id", unique = true)
    private TutorProfile tutor;

    @Column(nullable = false)
    private String pixKey;

    @Column(nullable = false)
    private String pixKeyType; 
}