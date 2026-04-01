package com.example.mathmatch.modules.student.model;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import com.example.mathmatch.modules.tutor.model.Subject;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "student_profiles")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentProfile {

    @Id
    @Column(name = "user_id")
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "grade")
    private String grade;

    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_payment_method", length = 30)
    private PaymentMethod preferredPaymentMethod;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "student_subjects_interest",
            joinColumns = @JoinColumn(name = "student_id"),
            inverseJoinColumns = @JoinColumn(name = "subject_id")
    )
    @Builder.Default
    private Set<Subject> subjectsInterest = new HashSet<>();
}

