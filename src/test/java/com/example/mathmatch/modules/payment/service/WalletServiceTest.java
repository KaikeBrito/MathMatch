package com.example.mathmatch.modules.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.payment.dto.WithdrawRequestDTO;
import com.example.mathmatch.modules.payment.enums.TransactionStatus;
import com.example.mathmatch.modules.payment.enums.TransactionType;
import com.example.mathmatch.modules.payment.enums.WalletGatewayStatus;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Wallet;
import com.example.mathmatch.modules.payment.model.WalletTransaction;
import com.example.mathmatch.modules.payment.repository.WalletRepository;
import com.example.mathmatch.modules.payment.repository.WalletTransactionRepository;
import com.example.mathmatch.modules.tutor.model.TutorProfile;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    @InjectMocks private WalletService walletService;
    @Mock private WalletRepository walletRepository;
    @Mock private WalletTransactionRepository transactionRepository;
    @Mock private PaymentGateway paymentGateway;

    @Test
    @DisplayName("Erro: Não deve permitir saque se a conta bancária não estiver ativa (KYC)")
    void shouldDenyWithdrawIfAccountNotActive() {
        UUID tutorId = UUID.randomUUID();
        Wallet wallet = Wallet.builder()
                .balanceCents(10000) // R$ 100,00
                .gatewayAccountId("acct_123")
                .gatewayStatus(WalletGatewayStatus.PENDING) // Pendente
                .build();

        when(walletRepository.findByTutorIdWithLock(tutorId)).thenReturn(Optional.of(wallet));

        WithdrawRequestDTO request = new WithdrawRequestDTO(5000); // R$ 50,00

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, 
            () -> walletService.initiateWithdrawTransaction(tutorId, request));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertEquals("Sua conta bancária está em análise ou pendente. Aguarde aprovação.", ex.getReason());
    }

    @Test
    @DisplayName("Erro: Não deve permitir saque menor que R$ 50,00")
    void shouldDenySmallWithdrawAmount() {
        UUID tutorId = UUID.randomUUID();
        Wallet wallet = Wallet.builder()
                .balanceCents(10000)
                .gatewayAccountId("acct_123")
                .gatewayStatus(WalletGatewayStatus.ACTIVE)
                .build();

        when(walletRepository.findByTutorIdWithLock(tutorId)).thenReturn(Optional.of(wallet));

        WithdrawRequestDTO request = new WithdrawRequestDTO(4999); // R$ 49,99

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, 
            () -> walletService.initiateWithdrawTransaction(tutorId, request));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("Valor mínimo para saque é R$ 50,00.", ex.getReason());
    }

    @Test
    @DisplayName("Erro: Não deve permitir saque com saldo insuficiente")
    void shouldDenyInsufficientFunds() {
        UUID tutorId = UUID.randomUUID();
        Wallet wallet = Wallet.builder()
                .balanceCents(4000) // R$ 40,00
                .gatewayAccountId("acct_123")
                .gatewayStatus(WalletGatewayStatus.ACTIVE)
                .build();

        when(walletRepository.findByTutorIdWithLock(tutorId)).thenReturn(Optional.of(wallet));

        WithdrawRequestDTO request = new WithdrawRequestDTO(5000); // R$ 50,00

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, 
            () -> walletService.initiateWithdrawTransaction(tutorId, request));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals("Saldo insuficiente.", ex.getReason());
    }

    @Test
    @DisplayName("Sucesso: Deve iniciar transação, debitar saldo e salvar status PROCESSING")
    void shouldInitiateWithdrawSuccessfully() {
        UUID tutorId = UUID.randomUUID();
        TutorProfile tutor = new TutorProfile();
        tutor.setId(tutorId);

        Wallet wallet = Wallet.builder()
                .tutor(tutor)
                .balanceCents(10000) // R$ 100,00
                .gatewayAccountId("acct_123")
                .gatewayStatus(WalletGatewayStatus.ACTIVE)
                .build();

        when(walletRepository.findByTutorIdWithLock(tutorId)).thenReturn(Optional.of(wallet));
        when(transactionRepository.save(any(WalletTransaction.class))).thenAnswer(i -> i.getArgument(0));

        WithdrawRequestDTO request = new WithdrawRequestDTO(5000); // R$ 50,00

        WalletTransaction tx = walletService.initiateWithdrawTransaction(tutorId, request);

        // Validações
        assertEquals(5000, wallet.getBalanceCents()); // Deduziu 50, sobrou 50
        assertEquals(TransactionStatus.PROCESSING, tx.getStatus());
        assertEquals(TransactionType.DEBIT, tx.getType());
        verify(walletRepository).save(wallet);
    }

    @Test
    @DisplayName("Estorno: Se o saque falhar no Gateway, deve devolver o dinheiro")
    void shouldRefundBalanceIfFinalizeFails() {
        UUID txId = UUID.randomUUID();
        TutorProfile tutor = new TutorProfile();
        tutor.setId(UUID.randomUUID());
        
        Wallet wallet = Wallet.builder()
                .tutor(tutor)
                .balanceCents(5000) // Saldo atual pós-débito
                .build();
        
        tutor.setWallet(wallet); // Vincula

        WalletTransaction transaction = WalletTransaction.builder()
                .id(txId)
                .tutor(tutor)
                .amountCents(5000) // Valor que tentou sacar
                .status(TransactionStatus.PROCESSING)
                .build();

        when(transactionRepository.findById(txId)).thenReturn(Optional.of(transaction));
        // Mock do Lock para o estorno
        when(walletRepository.findByTutorIdWithLock(tutor.getId())).thenReturn(Optional.of(wallet));

        // Executa finalização com FALHA
        walletService.finalizeWithdrawTransaction(txId, TransactionStatus.FAILED);

        // Verifica Estorno
        assertEquals(10000, wallet.getBalanceCents()); // 50 (que tinha) + 50 (estorno)
        assertEquals(TransactionStatus.FAILED, transaction.getStatus());
        verify(walletRepository).save(wallet);
    }
}