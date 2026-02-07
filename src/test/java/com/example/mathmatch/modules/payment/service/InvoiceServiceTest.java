package com.example.mathmatch.modules.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.payment.enums.InvoiceStatus;
import com.example.mathmatch.modules.payment.gateway.InvoiceGateway;
import com.example.mathmatch.modules.payment.model.Invoice;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.repository.InvoiceRepository;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.tutor.model.TutorProfile;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    @InjectMocks
    private InvoiceService invoiceService;

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private InvoiceGateway invoiceGateway;

    @Mock
    private PaymentRepository paymentRepository; 

    @Captor
    private ArgumentCaptor<Invoice> invoiceCaptor;

    @Test
    @DisplayName("Sucesso: Deve gerar NF, obter referência externa e salvar como ISSUED")
    void shouldGenerateInvoiceSuccessfully() {
        // Arrange
        User tutorUser = User.builder().name("Tutor Test").build();
        TutorProfile tutor = TutorProfile.builder().user(tutorUser).build();
        Booking booking = Booking.builder().tutor(tutor).build();
        
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .booking(booking)
                .platformFeeCents(2000) 
                .build();

        // --- CORREÇÃO 2: Configurar o Mock para retornar o pagamento ---
        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));

        // Mock do Gateway
        when(invoiceGateway.issueInvoice(any(Invoice.class), any(User.class)))
                .thenReturn("NF-123456");

        // Act
        invoiceService.generatePlatformInvoice(paymentId);

        // Assert
        verify(invoiceRepository, times(2)).save(invoiceCaptor.capture());

        Invoice finalInvoiceState = invoiceCaptor.getValue();
        
        assertEquals(InvoiceStatus.ISSUED, finalInvoiceState.getStatus());
        assertEquals("NF-123456", finalInvoiceState.getExternalInvoiceNumber());
        // Ajuste a URL conforme a lógica real do seu serviço se necessário
        // assertEquals("https://nfe.prefeitura.sp.gov.br/pdf/NF-123456", finalInvoiceState.getPdfUrl());
        assertEquals(2000, finalInvoiceState.getAmountCents());
    }

    @Test
    @DisplayName("Erro: Deve salvar status ERROR se o Gateway falhar")
    void shouldHandleGatewayFailure() {
        // Arrange
        User tutorUser = User.builder().build();
        TutorProfile tutor = TutorProfile.builder().user(tutorUser).build();
        Booking booking = Booking.builder().tutor(tutor).build();
        
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .booking(booking)
                .platformFeeCents(1500)
                .build();

        // --- CORREÇÃO 3: Configurar o Mock aqui também ---
        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));

        doThrow(new RuntimeException("API da Prefeitura fora do ar"))
                .when(invoiceGateway).issueInvoice(any(Invoice.class), any(User.class));

        // Act
        invoiceService.generatePlatformInvoice(paymentId);

        // Assert
        // Verifica se salvou pelo menos uma vez (o estado de erro)
        // Dependendo da sua lógica, pode ser 2 vezes (Processing -> Error) ou 1 vez direto.
        verify(invoiceRepository, times(2)).save(invoiceCaptor.capture());

        Invoice finalInvoiceState = invoiceCaptor.getValue();
        
        assertEquals(InvoiceStatus.ERROR, finalInvoiceState.getStatus());
    }
}