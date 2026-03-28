# Domínio: Carteira e pagamentos (Wallet + Payments)

Tutores consultam saldo, cadastram conta bancária/PIX, pedem saque e veem histórico. Alunos iniciam pagamento de aulas; o gateway notifica o sistema via webhook.

## Wallet (`/api/v1/wallet`)

| Método | Caminho | Papel | Descrição |
|--------|---------|-------|-----------|
| GET | `/api/v1/wallet` | TUTOR | Resumo (saldo, PIX cadastrado) |
| POST | `/api/v1/wallet/bank-account` | TUTOR | Registra/atualiza conta + onboarding gateway |
| POST | `/api/v1/wallet/withdraw` | TUTOR | Solicita saque |
| GET | `/api/v1/wallet/history` | TUTOR | Transações paginadas |

- **Controller:** `modules.payment.controller.WalletController`
- **Service:** `modules.payment.service.WalletService`
- **Persistência:** `WalletRepository`, `BankAccountRepository`, `WalletTransactionRepository`, `TutorProfileRepository`, integração `PaymentGateway` → tabelas `wallets`, `bank_accounts`, `wallet_transactions`, etc.

## Payments (`/api/v1/payments`)

| Método | Caminho | Papel | Descrição |
|--------|---------|-------|-----------|
| POST | `/api/v1/payments` | STUDENT | Inicia cobrança |
| POST | `/api/v1/payments/{paymentId}/reconcile` | ADMIN | Reconciliação manual |

- **Controller:** `modules.payment.controller.PaymentController`
- **Service:** `modules.payment.service.PaymentService`

## Webhooks (`/api/v1/webhooks`)

| Método | Caminho | Auth | Descrição |
|--------|---------|------|-----------|
| POST | `/api/v1/webhooks/payment` | Público (permitAll) | Eventos do gateway (ex.: Asaas) |

- **Controller:** `modules.payment.controller.WebhookController`

## Diagrama: resumo da carteira (GET /wallet)

```mermaid
sequenceDiagram
    participant Client
    participant WalletController
    participant WalletService
    participant WalletRepository
    participant BankAccountRepository
    participant DB as Database

    Client->>WalletController: GET /api/v1/wallet + JWT
    WalletController->>WalletService: getWalletSummary(tutorUserId)
    WalletService->>WalletRepository: findByTutorId
    WalletRepository->>DB: SELECT wallets ...
    WalletService->>BankAccountRepository: findByTutorId
    BankAccountRepository->>DB: SELECT bank_accounts ...
    WalletService-->>WalletController: WalletSummaryDTO
    WalletController-->>Client: 200 OK
```

## Diagrama: webhook de pagamento

```mermaid
sequenceDiagram
    participant Gateway as Payment_Gateway
    participant WebhookController
    participant PaymentService
    participant PaymentRepository
    participant DB as Database

    Gateway->>WebhookController: POST /api/v1/webhooks/payment
    WebhookController->>PaymentService: processar evento (payload)
    PaymentService->>PaymentRepository: find/update por external_reference
    PaymentRepository->>DB: SELECT/UPDATE payments ...
    PaymentService-->>WebhookController: ok
    WebhookController-->>Gateway: 200/204
```

Para o fluxo completo aluno → checkout → confirmação, combine este documento com `BookingService` / status de `bookings` conforme regras em `PaymentService`.
