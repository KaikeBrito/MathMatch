# Domínio: Notificações (Notifications)

Camada **assíncrona** para e-mails transacionais (confirmação de pagamento, lembrete de aula, reset de senha, verificação de conta, cancelamento de reserva). Não expõe endpoints REST próprios: é consumida por **Auth**, **Payment**, agendamentos, etc.

## Contrato da aplicação

- **Interface:** `modules.notifications.service.NotificationService`
- **Implementação primária:** `AsyncNotificationProducer` (`@Primary`) — monta `EmailRequest` com `NotificationType` e parâmetros e publica via **Redis Stream** (`RedisStreamProducer`).
- **Consumo:** `RedisStreamConsumer` processa mensagens e delega o envio (ex.: `EmailSenderService`).

Outras implementações podem existir para ambiente de desenvolvimento (`ConsoleNotificationService`) ou envio direto; o desacoplamento fica na interface.

## Tipos (`NotificationType`)

Incluem, entre outros: confirmação de pagamento, lembrete de aula, recuperação de senha, verificação de conta, cancelamento de booking — cada um com mapa de parâmetros esperados (nomes de aluno/tutor, links, datas).

## Infraestrutura Redis Stream

- **Configuração:** `config.RedisStreamConfig` — em testes costuma ficar **desabilitada** (`@Profile("!test")`) para não exigir stream em contexto de integração unitário.

## Diagrama: publicar notificação

```mermaid
sequenceDiagram
    participant Caller as AuthService / PaymentService / ...
    participant Notif as AsyncNotificationProducer
    participant Producer as RedisStreamProducer
    participant Stream as Redis Stream
    participant Consumer as RedisStreamConsumer
    participant Mail as EmailSenderService

    Caller->>Notif: sendPasswordReset(...) ou sendPaymentConfirmation(...)
    Notif->>Producer: publish(EmailRequest)
    Producer->>Stream: XADD ...
    Consumer->>Stream: read / process
    Consumer->>Mail: envio SMTP ou provider
```
