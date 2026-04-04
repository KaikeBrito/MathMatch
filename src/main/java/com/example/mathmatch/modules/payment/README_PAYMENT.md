# Documentação da Arquitetura MathMatch

## 4. Serviço de Pagamento com API Gateway
Fluxo de integração com Gateway e confirmação assíncrona.

```mermaid
sequenceDiagram
    participant Aluno
    participant API as PaymentService
    participant DB as Database
    participant Gateway as MockGateway
    participant Webhook as WebhookController

    Aluno->>API: POST /payments
    API->>DB: Verifica Booking (Idempotência)
    
    alt Novo Pagamento
        API->>DB: Salva Payment (PENDING)
        API->>Gateway: createTransaction()
        Gateway-->>API: Link + ID Externo
    end
    
    API-->>Aluno: Checkout URL

    Note over Gateway, Webhook: Confirmação (Webhook)
    Gateway->>Webhook: POST /webhooks (APPROVED)
    Webhook->>API: processWebhook()
    
    par Atualização Dupla
        API->>DB: Update Payment -> APPROVED
        API->>DB: Update Booking -> CONFIRMED
    end
    
    API-->>Gateway: 200 OK
