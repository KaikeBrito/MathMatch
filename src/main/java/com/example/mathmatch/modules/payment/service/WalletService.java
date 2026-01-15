package com.example.mathmatch.modules.payment.service;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.payment.dto.BankAccountDTO;
import com.example.mathmatch.modules.payment.dto.WalletSummaryDTO;
import com.example.mathmatch.modules.payment.dto.WithdrawRequestDTO;
import com.example.mathmatch.modules.payment.enums.TransactionStatus;
import com.example.mathmatch.modules.payment.enums.TransactionType;
import com.example.mathmatch.modules.payment.enums.WalletGatewayStatus;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.BankAccount;
import com.example.mathmatch.modules.payment.model.Wallet;
import com.example.mathmatch.modules.payment.model.WalletTransaction;
import com.example.mathmatch.modules.payment.repository.BankAccountRepository;
import com.example.mathmatch.modules.payment.repository.WalletRepository;
import com.example.mathmatch.modules.payment.repository.WalletTransactionRepository;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class WalletService {

    private final TutorProfileRepository tutorRepository;
    private final WalletRepository walletRepository;
    private final BankAccountRepository bankAccountRepository;
    private final WalletTransactionRepository transactionRepository;
    private final PaymentGateway paymentGateway;

    @Autowired
    @Lazy
    private WalletService walletService;
    
    @Transactional(readOnly = true)
    public WalletSummaryDTO getWalletSummary(UUID tutorId) {
        Wallet wallet = walletRepository.findByTutorId(tutorId)
                .orElse(Wallet.builder().balanceCents(0).build());

        return new WalletSummaryDTO(
                wallet.getBalanceCents(),
                bankAccountRepository.findByTutorId(tutorId).map(BankAccount::getPixKey).orElse(null)
        );
    }

    @Transactional
    public void registerBankAccount(UUID tutorId, BankAccountDTO dto) {
        TutorProfile tutor = tutorRepository.getReferenceById(tutorId);
        
        Wallet wallet = walletRepository.findByTutorId(tutorId)
                .orElse(Wallet.builder().tutor(tutor).build());

        BankAccount account = bankAccountRepository.findByTutorId(tutorId)
                .orElse(BankAccount.builder().tutor(tutor).build());
        
        account.setPixKey(dto.pixKey());
        account.setPixKeyType(dto.pixKeyType());
        bankAccountRepository.save(account);

        if (wallet.getGatewayAccountId() == null) {
            try {
                String recipientId = paymentGateway.createRecipientAccount(tutor, dto);
                
                wallet.setGatewayAccountId(recipientId);
                wallet.setGatewayStatus(WalletGatewayStatus.PENDING);
                
                log.info("📝 Tutor {} iniciou onboarding. Status: PENDING", tutorId);
            } catch (Exception e) {
                log.error("Erro no onboarding do Gateway", e);
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Erro ao criar conta no provedor.");
            }
        }
        walletRepository.save(wallet);
    }

    public void requestWithdraw(UUID tutorId, WithdrawRequestDTO request) {
        WalletTransaction transaction = walletService.initiateWithdrawTransaction(tutorId, request);

        try {
        	Wallet wallet = walletRepository.findByTutorId(tutorId)
                    .orElseThrow(() -> new IllegalStateException("Carteira não encontrada após início do saque"));
        	
            paymentGateway.transferFunds(wallet.getGatewayAccountId(), request.amountCents());

            walletService.finalizeWithdrawTransaction(transaction.getId(), TransactionStatus.COMPLETED);
            log.info("💸 Saque realizado com sucesso: ID {}", transaction.getId());

        } catch (Exception e) {
            log.error("❌ Falha no saque ID {}: {}. Iniciando estorno.", transaction.getId(), e.getMessage());
            walletService.finalizeWithdrawTransaction(transaction.getId(), TransactionStatus.FAILED);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Erro no processamento bancário. O valor foi estornado.");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public WalletTransaction initiateWithdrawTransaction(UUID tutorId, WithdrawRequestDTO request) {
        Wallet wallet = walletRepository.findByTutorIdWithLock(tutorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Carteira não encontrada."));

        if (wallet.getGatewayAccountId() == null) {
             throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Conta bancária não configurada.");
        }
        if (wallet.getGatewayStatus() != WalletGatewayStatus.ACTIVE) {
             throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sua conta bancária está em análise ou pendente. Aguarde aprovação.");
        }

        if (request.amountCents() < 5000) { 
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Valor mínimo para saque é R$ 50,00.");
        }
        if (wallet.getBalanceCents() < request.amountCents()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Saldo insuficiente.");
        }

        wallet.withdraw(request.amountCents());
        walletRepository.save(wallet);

        WalletTransaction transaction = WalletTransaction.builder()
                .tutor(wallet.getTutor()) 
                .type(TransactionType.DEBIT)
                .status(TransactionStatus.PROCESSING) 
                .amountCents(request.amountCents())
                .balanceAfterCents(wallet.getBalanceCents())
                .description("Saque em processamento")
                .build();
        
        return transactionRepository.save(transaction);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void finalizeWithdrawTransaction(UUID transactionId, TransactionStatus finalStatus) {
        WalletTransaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalStateException("Transação perdida ID: " + transactionId));

        transaction.setStatus(finalStatus);

        if (finalStatus == TransactionStatus.FAILED) {
            Wallet wallet = transaction.getTutor().getWallet();
            wallet = walletRepository.findByTutorIdWithLock(wallet.getTutor().getId()).orElseThrow();
            
            wallet.deposit(transaction.getAmountCents());
            transaction.setDescription("Saque falhou - Valor estornado");
            transaction.setBalanceAfterCents(wallet.getBalanceCents());
            
            walletRepository.save(wallet);
        } else {
            transaction.setDescription("Saque finalizado via PIX");
        }

        transactionRepository.save(transaction);
    }
    
    @Transactional(readOnly = true)
    public Page<WalletTransaction> getHistory(UUID tutorId, Pageable pageable) {
        return transactionRepository.findAllByTutorIdOrderByCreatedAtDesc(tutorId, pageable);
    }
}