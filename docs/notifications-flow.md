# Domínio: Notificações (Notifications)

Camada **assíncrona** para e-mails transacionais (confirmação de pagamento, lembrete de aula, reset de senha, verificação de conta, cancelamento de reserva). Não expõe endpoints REST próprios: é consumida por **Auth**, **Payment**, agendamentos, etc.

---

## Contrato da aplicação

- **Interface:** `modules.notifications.service.NotificationService`
- **Implementação primária:** `AsyncNotificationProducer` (`@Primary`) — monta `EmailRequest` com `NotificationType` e parâmetros e publica via **Redis Stream** (`RedisStreamProducer`).
- **Consumo:** `RedisStreamConsumer` processa mensagens e delega o envio (ex.: `EmailSenderService`).

Outras implementações podem existir para ambiente de desenvolvimento (`ConsoleNotificationService`) ou envio direto; o desacoplamento fica na interface.

## Tipos (`NotificationType`)

Incluem, entre outros: confirmação de pagamento, lembrete de aula, recuperação de senha, verificação de conta, cancelamento de booking — cada um com mapa de parâmetros esperados (nomes de aluno/tutor, links, datas).

## Infraestrutura Redis Stream

- **Configuração:** `config.RedisStreamConfig` — desabilitada em testes (`@Profile("!test")`) para não exigir stream em contexto de integração unitário.
- **Stream:** `notifications-stream`, grupo de consumidores `email-group`.

### Consumer name único por instância

Em ambientes com múltiplas instâncias da aplicação, cada JVM registra um consumer com nome `consumer-{uuid}` (8 caracteres aleatórios gerados via `UUID.randomUUID()`). Isso evita conflitos no **PEL** (Pending Entries List) do Redis Streams.

Antes da auditoria de robustez, todas as instâncias usavam o nome fixo `"instance-1"`. Em deploys horizontais, isso causava uma condição onde o Redis entregava mensagens pendentes de uma instância para outra com o mesmo nome, resultando em reprocessamento ou perda de ACK:

```
Antes:  consumer "instance-1" (todas as JVMs)  → conflito no PEL
Agora:  consumer "consumer-a3f2b1c0" (JVM 1)
        consumer "consumer-7e4d9a12" (JVM 2)   → sem conflito
```

O nome é registrado no log de startup em nível INFO para facilitar troubleshooting: `"📡 [REDIS] Consumer registrado: consumer-a3f2b1c0"`.

## Redução de PII nos logs

Endereços de e-mail são dados pessoais (PII) que não devem aparecer em logs de produção por padrão. A auditoria de robustez alterou o nível de log nos seguintes componentes:

| Componente | Antes | Depois |
|-----------|-------|--------|
| `RedisStreamProducer` | INFO com e-mail do destinatário | INFO com tipo de notificação apenas (sem e-mail) |
| `RedisStreamConsumer` | INFO com e-mail do destinatário | INFO com tipo de notificação apenas (sem e-mail) |
| `EmailSenderService` | INFO com e-mail do destinatário | DEBUG com e-mail (visível apenas em dev/debug) |
| `AuthService` | INFO com e-mail em signup/reset | INFO sem e-mail |

Em ambiente de desenvolvimento, habilitar `logging.level.com.example.mathmatch.modules.notifications=DEBUG` exibe os endereços para troubleshooting.

## Diagrama: publicar e consumir notificação

```mermaid
sequenceDiagram
    participant Caller as AuthService / PaymentService / ...
    participant Notif as AsyncNotificationProducer
    participant Producer as RedisStreamProducer
    participant Stream as Redis Stream
    participant Consumer as RedisStreamConsumer (consumer-{uuid})
    participant Mail as EmailSenderService

    Caller->>Notif: sendPasswordReset(...) ou sendPaymentConfirmation(...)
    Notif->>Producer: publish(EmailRequest)
    Note over Producer: Log INFO: tipo da notificação (sem e-mail)
    Producer->>Stream: XADD notifications-stream {type, to, params}
    Consumer->>Stream: XREADGROUP GROUP email-group CONSUMER consumer-{uuid}
    Stream-->>Consumer: EmailRequest
    Consumer->>Mail: envio SMTP (Thymeleaf template)
    Note over Mail: Log DEBUG: e-mail do destinatário
    Mail-->>Consumer: Sucesso
    Consumer->>Stream: XACK (remove do PEL)
```
