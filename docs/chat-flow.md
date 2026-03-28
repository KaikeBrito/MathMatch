# Domínio: Chat (mensagens)

Mensagens entre usuários que possuem **interação via agendamento** (regra em `BookingRepository.hasActiveInteraction`). Há API REST e canal STOMP/WebSocket.

## Endpoints REST

| Método | Caminho | Descrição |
|--------|---------|-----------|
| POST | `/api/v1/messages` | Envia mensagem (também dispara push via `SimpMessagingTemplate`) |
| GET | `/api/v1/messages/{recipientId}` | Histórico paginado |
| PUT | `/api/v1/messages/{senderId}/read` | Marca como lidas |

## WebSocket (STOMP)

- **Mapeamento:** `@MessageMapping("/chat")` — cliente envia para `/app/chat` (prefixo depende de `WebSocketConfig`).
- O remetente é obtido do `Principal` (JWT), não do corpo da mensagem.

## Componentes

- **Controller:** `modules.communication.controller.ChatController`
- **Service:** `modules.communication.service.ChatService`
- **Persistência:** `ChatRepository`, `UserRepository`, `BookingRepository` → `chat_messages`, `users`, `bookings`

## Diagrama: enviar mensagem (REST)

```mermaid
sequenceDiagram
    participant Client
    participant ChatController
    participant ChatService
    participant UserRepository
    participant BookingRepository
    participant ChatRepository
    participant DB as Database
    participant STOMP as SimpMessagingTemplate

    Client->>ChatController: POST /api/v1/messages + JWT + ChatMessageDTO
    ChatController->>ChatService: saveMessage(senderId, dto)
    ChatService->>BookingRepository: hasActiveInteraction(sender, recipient)
    BookingRepository->>DB: SELECT bookings ...
    alt Sem interação válida
        ChatService-->>Client: 403 FORBIDDEN
    else Permitido
        ChatService->>UserRepository: getReferenceById (sender/recipient)
        ChatService->>ChatRepository: save(ChatMessage)
        ChatRepository->>DB: INSERT chat_messages ...
        ChatRepository-->>ChatService: ChatMessage
        ChatController->>STOMP: convertAndSendToUser (recipient, sender)
        ChatController-->>Client: 200 OK + mensagem
    end
```

## Diagrama: histórico (GET /messages/{recipientId})

```mermaid
sequenceDiagram
    participant Client
    participant ChatController
    participant ChatService
    participant ChatRepository
    participant DB as Database

    Client->>ChatController: GET /api/v1/messages/{recipientId}?page=&size=
    ChatController->>ChatService: getChatHistory(userId, recipientId, pageable)
    ChatService->>ChatRepository: query paginada (cache condicional pág. 0)
    ChatRepository->>DB: SELECT chat_messages ...
    DB-->>ChatRepository: Page ChatMessage
    ChatService-->>ChatController: Page
    ChatController-->>Client: 200 OK
```
