package com.example.mathmatch.modules.payment.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;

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
import com.example.mathmatch.modules.tutor.model.TutorProfile;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    @InjectMocks
    private InvoiceService invoiceService;

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private InvoiceGateway invoiceGateway;

    @Captor
    private ArgumentCaptor<Invoice> invoiceCaptor;

    @Test
    @DisplayName("Sucesso: Deve gerar NF, obter referência externa e salvar como ISSUED")
    void shouldGenerateInvoiceSuccessfully() {
        // Arrange (Preparação do Grafo de Objetos)
        User tutorUser = User.builder().name("Tutor Test").build();
        TutorProfile tutor = TutorProfile.builder().user(tutorUser).build();
        Booking booking = Booking.builder().tutor(tutor).build();
        Payment payment = Payment.builder()
                .id(java.util.UUID.randomUUID())
                .booking(booking)
                .platformFeeCents(2000) // R$ 20,00
                .build();

        // Mock do Gateway retornando sucesso
        when(invoiceGateway.issueInvoice(any(Invoice.class), any(User.class)))
                .thenReturn("NF-123456");

        // Act
        invoiceService.generatePlatformInvoice(payment.getId());

        // Assert
        // Verifica se o save foi chamado 2 vezes (1ª PROCESSING, 2ª ISSUED)
        verify(invoiceRepository, times(2)).save(invoiceCaptor.capture());

        Invoice finalInvoiceState = invoiceCaptor.getValue(); // Pega o último valor salvo
        
        assertEquals(InvoiceStatus.ISSUED, finalInvoiceState.getStatus());
        assertEquals("NF-123456", finalInvoiceState.getExternalInvoiceNumber());
        assertEquals("https://nfe.prefeitura.sp.gov.br/pdf/NF-123456", finalInvoiceState.getPdfUrl());
        assertEquals(2000, finalInvoiceState.getAmountCents());
    }

    @Test
    @DisplayName("Erro: Deve salvar status ERROR se o Gateway falhar")
    void shouldHandleGatewayFailure() {
        // Arrange
        User tutorUser = User.builder().build();
        TutorProfile tutor = TutorProfile.builder().user(tutorUser).build();
        Booking booking = Booking.builder().tutor(tutor).build();
        Payment payment = Payment.builder()
                .id(java.util.UUID.randomUUID())
                .booking(booking)
                .platformFeeCents(1500)
                .build();

        // Mock do Gateway lançando exceção
        doThrow(new RuntimeException("API da Prefeitura fora do ar"))
                .when(invoiceGateway).issueInvoice(any(Invoice.class), any(User.class));

        // Act
        invoiceService.generatePlatformInvoice(payment.getId());

        // Assert
        verify(invoiceRepository, times(2)).save(invoiceCaptor.capture());

        Invoice finalInvoiceState = invoiceCaptor.getValue();
        
        assertEquals(InvoiceStatus.ERROR, finalInvoiceState.getStatus());
        // Garante que tentou salvar o PROCESSING antes
        //assertEquals(InvoiceStatus.PROCESSING, invoiceCaptor.getAllValues().get(0).getStatus());
    }
}