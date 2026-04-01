package com.example.mathmatch.modules.student.service;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.student.dto.StudentPaymentHistoryItemDTO;
import com.example.mathmatch.modules.student.dto.StudentPaymentsResponseDTO;
import com.example.mathmatch.modules.student.dto.UpdateStudentPaymentsRequestDTO;
import com.example.mathmatch.modules.student.model.StudentProfile;
import com.example.mathmatch.modules.student.repository.StudentProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentPaymentsServiceTest {

    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private PaymentRepository paymentRepository;

    @InjectMocks
    private StudentPaymentsService service;

    @Test
    @DisplayName("GET payments: deve retornar cpf, preferredMethod e histórico (limit saneado)")
    void shouldReturnPaymentsReadModel() {
        UUID studentId = UUID.randomUUID();
        User student = User.builder().id(studentId).cpf("12345678900").build();

        StudentProfile profile = StudentProfile.builder()
                .user(student)
                .preferredPaymentMethod(PaymentMethod.PIX)
                .build();

        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.of(profile));
        when(paymentRepository.findStudentPaymentHistory(eq(studentId), any()))
                .thenReturn(List.of(StudentPaymentHistoryItemDTO.builder().build()));

        StudentPaymentsResponseDTO res = service.getMyPayments(student, 999);

        assertEquals("12345678900", res.cpf());
        assertEquals(PaymentMethod.PIX, res.preferredMethod());
        assertNotNull(res.history());
        assertEquals(1, res.history().size());
        verify(paymentRepository).findStudentPaymentHistory(eq(studentId), any());
    }

    @Test
    @DisplayName("GET payments: sem profile deve retornar preferredMethod null e history vazia quando repo retornar null")
    void shouldHandleMissingProfileAndNullHistory() {
        UUID studentId = UUID.randomUUID();
        User student = User.builder().id(studentId).cpf(null).build();

        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.empty());
        when(paymentRepository.findStudentPaymentHistory(eq(studentId), any())).thenReturn(null);

        StudentPaymentsResponseDTO res = service.getMyPayments(student, 0);

        assertNull(res.cpf());
        assertNull(res.preferredMethod());
        assertNotNull(res.history());
        assertTrue(res.history().isEmpty());
    }

    @Test
    @DisplayName("PATCH payments: deve salvar preferredMethod no profile e retornar read-model")
    void shouldUpdatePreferredMethod() {
        UUID studentId = UUID.randomUUID();
        User student = User.builder().id(studentId).cpf("123").build();

        StudentProfile existing = StudentProfile.builder()
                .user(student)
                .preferredPaymentMethod(null)
                .build();

        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.of(existing));
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(i -> i.getArgument(0));
        when(paymentRepository.findStudentPaymentHistory(eq(studentId), any())).thenReturn(List.of());

        var res = service.updatePreferredMethod(student, new UpdateStudentPaymentsRequestDTO(PaymentMethod.CREDIT_CARD));

        assertEquals(PaymentMethod.CREDIT_CARD, res.preferredMethod());
        verify(studentProfileRepository).save(existing);
    }
}

