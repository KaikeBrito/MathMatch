package com.example.mathmatch.modules.payment.controller;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.payment.dto.PaymentRequest;
import com.example.mathmatch.modules.payment.dto.PaymentResponse;
import com.example.mathmatch.modules.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<PaymentResponse> initPayment(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid PaymentRequest request
    ) {
        PaymentResponse response = paymentService.initPayment(user.getId(), request);
        return ResponseEntity.ok(response);
    }

    /**
     * Endpoint administrativo para forçar a verificação de status no Gateway
     * caso o Webhook tenha falhado ou se perdido.
     */
    @PostMapping("/{paymentId}/reconcile")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PaymentResponse> reconcile(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentService.forceReconciliation(paymentId));
    }
}