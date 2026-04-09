package com.example.mathmatch.modules.payment.controller;

import com.example.mathmatch.config.security.RateLimit;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.payment.dto.*;
import com.example.mathmatch.modules.payment.model.WalletTransaction;
import com.example.mathmatch.modules.payment.service.WalletService;
import com.example.mathmatch.shared.dto.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/wallet")
@RequiredArgsConstructor
@Tag(name = "Wallet", description = "Carteira do tutor: saldo, conta bancária, saques e extrato")
public class WalletController {

    private final WalletService walletService;

    @GetMapping
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<WalletSummaryDTO> getSummary(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(walletService.getWalletSummary(user.getId()));
    }

    @PostMapping("/bank-account")
    @PreAuthorize("hasRole('TUTOR')")
    @RateLimit(requests = 3, windowInSeconds = 3600)
    public ResponseEntity<Void> registerBankAccount(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid BankAccountDTO dto
    ) {
        walletService.registerBankAccount(user.getId(), dto);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/withdraw")
    @PreAuthorize("hasRole('TUTOR')")
    @RateLimit(requests = 3, windowInSeconds = 86400)
    public ResponseEntity<Void> requestWithdraw(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid WithdrawRequestDTO request
    ) {
        walletService.requestWithdraw(user.getId(), request);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/history")
    @PreAuthorize("hasRole('TUTOR')")
    public ResponseEntity<PageResponse<WalletTransactionResponse>> getHistory(
            @AuthenticationPrincipal User user,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<WalletTransaction> transactions = walletService.getHistory(user.getId(), pageable);

        return ResponseEntity.ok(PageResponse.of(transactions.map(t -> new WalletTransactionResponse(
                t.getId(),
                t.getType().name(),
                t.getAmountCents(),
                t.getBalanceAfterCents(),
                t.getDescription(),
                t.getCreatedAt()
        ))));
    }
}