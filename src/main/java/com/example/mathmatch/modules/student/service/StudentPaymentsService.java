package com.example.mathmatch.modules.student.service;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.student.dto.StudentPaymentsResponseDTO;
import com.example.mathmatch.modules.student.dto.UpdateStudentPaymentsRequestDTO;
import com.example.mathmatch.modules.student.model.StudentProfile;
import com.example.mathmatch.modules.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class StudentPaymentsService {

    private final StudentProfileRepository studentProfileRepository;
    private final PaymentRepository paymentRepository;

    @Transactional
    public StudentProfile getOrCreateProfile(User currentUser) {
        return studentProfileRepository.findById(currentUser.getId())
                .orElseGet(() -> studentProfileRepository.save(StudentProfile.builder()
                        .user(currentUser)
                        .grade(null)
                        .preferredPaymentMethod(null)
                        .build()));
    }

    @Transactional(readOnly = true)
    public StudentPaymentsResponseDTO getMyPayments(User currentUser, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        StudentProfile profile = studentProfileRepository.findById(currentUser.getId()).orElse(null);

        var history = paymentRepository.findStudentPaymentHistory(
                currentUser.getId(),
                PageRequest.of(0, safeLimit)
        );

        return StudentPaymentsResponseDTO.builder()
                .cpf(currentUser.getCpf())
                .preferredMethod(profile != null ? profile.getPreferredPaymentMethod() : null)
                .history(history != null ? history : List.of())
                .build();
    }

    @Transactional
    public StudentPaymentsResponseDTO updatePreferredMethod(User currentUser, UpdateStudentPaymentsRequestDTO request) {
        StudentProfile profile = getOrCreateProfile(currentUser);
        profile.setPreferredPaymentMethod(request.preferredMethod());
        studentProfileRepository.save(profile);
        return getMyPayments(currentUser, 50);
    }
}

