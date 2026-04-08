# Domínio: Carteira e pagamentos (Wallet + Payments)

Tutores consultam saldo, cadastram conta bancária/PIX, pedem saque e veem histórico. Alunos iniciam pagamento de aulas; o gateway notifica o sistema via webhook.

---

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

---

## Proteções contra crédito duplo

O processamento de webhooks de pagamento é um ponto crítico: o gateway externo pode reenviar o mesmo evento múltiplas vezes (retries, instabilidade de rede, deploys). Sem proteção, o tutor receberia crédito duplicado na carteira e o booking seria marcado como pago mais de uma vez.

A aplicação implementa **3 camadas de defesa** independentes, cada uma suficiente para impedir crédito duplo isoladamente:

### Camada 1 — Idempotência via Redis

Ao receber um evento de webhook, o `PaymentService.processWebhook()` verifica se existe uma chave Redis `webhook::{eventId}`:
- **Chave não existe:** seta o valor `"PROCESSING"` e prossegue. Ao concluir com sucesso, atualiza para `"COMPLETED"` com TTL de 24 horas.
- **Chave já existe:** descarta o evento (retorna 200 ao gateway sem processamento).
- **Exceção durante processamento:** a chave é removida do Redis, permitindo que a próxima tentativa reprocesse o evento.

### Camada 2 — Lock pessimista na aprovação (`SELECT FOR UPDATE`)

O método `executePaymentApproval()` adquire um lock pessimista no registro `Payment` via `paymentRepository.findByIdWithLock()`:

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT p FROM Payment p WHERE p.id = :id")
Optional<Payment> findByIdWithLock(@Param("id") UUID id);
```

Se duas threads tentarem aprovar o mesmo pagamento simultaneamente, a segunda bloqueia no `SELECT FOR UPDATE` até a primeira fazer `COMMIT`. Nesse ponto, a segunda thread verifica que `status == APPROVED` e retorna sem alterar nada.

### Camada 3 — Optimistic lock e unique index no banco

- **`@Version` no `Payment`:** campo `version` (BIGINT) gerenciado pelo JPA. Se uma transação concorrente alterar o registro entre o `SELECT` e o `UPDATE`, o Hibernate lança `OptimisticLockException`, evitando sobrescrita silenciosa.
- **Partial unique index:** garante no nível de banco que cada booking tenha no máximo um pagamento ativo:

```sql
CREATE UNIQUE INDEX idx_one_active_payment_per_booking
ON payments(booking_id)
WHERE status <> 'FAILED';
```

### Segurança do webhook secret

A validação HMAC-SHA256 do header `asaas-access-token` permanece ativa. O **webhook secret** e os hashes calculados **não são mais logados** em nível INFO (antes da auditoria de robustez, o `@PostConstruct` exibia o valor do secret e a falha de validação logava ambos os hashes). O log de falha agora emite apenas uma mensagem genérica: "Assinatura de Webhook Inválida!".

---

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

## Diagrama: webhook de pagamento (com proteções)

```mermaid
sequenceDiagram
    participant Gateway as Asaas Gateway
    participant Webhook as WebhookController
    participant Service as PaymentService
    participant Redis
    participant Repo as PaymentRepository
    participant DB as Database

    Gateway->>Webhook: POST /api/v1/webhooks/payment (HMAC assinado)
    Webhook->>Service: processWebhook(payload, signatureHeader)

    Note over Service: Valida HMAC-SHA256

    Service->>Redis: GET webhook::{eventId}
    alt Chave já existe (PROCESSING ou COMPLETED)
        Service-->>Webhook: 200 OK (evento já processado)
        Webhook-->>Gateway: 200 OK
    else Chave não existe
        Service->>Redis: SET webhook::{eventId} = PROCESSING
        Service->>Repo: findByExternalReference(ref)
        Repo->>DB: SELECT payments WHERE external_ref = ?

        Note over Service: executePaymentApproval()

        Service->>Repo: findByIdWithLock(paymentId)
        Repo->>DB: SELECT ... FOR UPDATE
        alt Status já APPROVED
            Service-->>Webhook: 200 OK (já aprovado)
        else Status != APPROVED
            Service->>DB: UPDATE payment SET status=APPROVED, version=version+1
            Service->>DB: UPDATE booking SET status=CONFIRMED
            Service->>DB: UPDATE wallet SET balance += amount

            Note over DB: Unique index garante 1 payment ativo/booking
        end

        Service->>Redis: SET webhook::{eventId} = COMPLETED (TTL 24h)
        Service-->>Webhook: 200 OK
        Webhook-->>Gateway: 200 OK
    end
```

Para o fluxo completo aluno → checkout → confirmação, combine este documento com `BookingService` / status de `bookings` conforme regras em `PaymentService`.
