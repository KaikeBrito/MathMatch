# Domínio: Agendamentos (Bookings)

Criação de reserva a partir de um slot de disponibilidade, listagens por aluno/tutor, histórico paginado (futuras/passadas) e entrada na sala (credenciais de vídeo).

---

## Endpoints principais


| Método | Caminho                            | Papel       | Descrição                     |
| ------ | ---------------------------------- | ----------- | ----------------------------- |
| POST   | `/api/v1/bookings`                 | STUDENT     | Cria reserva para um `slotId` |
| GET    | `/api/v1/bookings/student`         | STUDENT     | Lista reservas do aluno       |
| GET    | `/api/v1/bookings/student/history` | STUDENT     | Histórico paginado do aluno   |
| GET    | `/api/v1/bookings/tutor`           | TUTOR       | Agenda do tutor               |
| GET    | `/api/v1/bookings/tutor/history`   | TUTOR       | Histórico paginado do tutor   |
| GET    | `/api/v1/bookings/{id}/join`       | Autenticado | Credenciais LiveKit / sala    |


- **Controller:** `modules.booking.controller.BookingController`
- **Serviços:** `BookingService` (CRUD de reserva), `MeetingOrchestratorService` (join)
- **Persistência:** `BookingRepository`, `AvailabilitySlotRepository`, `UserRepository` → `bookings`, `availability_slots`, `users`

## Regras de concorrência

`AvailabilitySlot` usa **versionamento otimista** (`@Version`). Em disputa pelo mesmo slot, o `BookingService` converte `ObjectOptimisticLockingFailureException` em resposta **409 CONFLICT**.

## Paginação do histórico

Os endpoints `/student/history` e `/tutor/history` agora suportam **paginação server-side** via `Pageable`, evitando que alunos e tutores com centenas de aulas passadas recebam tudo numa única requisição.

**Parâmetros de query aceitos:**


| Parâmetro | Tipo   | Default | Descrição                         |
| --------- | ------ | ------- | --------------------------------- |
| `page`    | int    | 0       | Número da página (zero-based)     |
| `size`    | int    | 20      | Quantidade de itens por página    |
| `sort`    | string | -       | Ordenação (ex.: `startTime,desc`) |


**Exemplo de chamada:**

```
GET /api/v1/bookings/student/history?page=0&size=10&sort=startTime,desc
```

**Resposta:** `BookingHistoryDTO` contendo dois campos `Page<BookingResponseDTO>`:

- `upcoming`: aulas futuras (paginadas)
- `history`: aulas passadas (paginadas)

Cada `Page` inclui metadados de paginação (`totalElements`, `totalPages`, `number`, `size`, `first`, `last`), permitindo que o frontend implemente infinite scroll ou paginação convencional.

**Implementação técnica:**

- `BookingController`: recebe `@ParameterObject @PageableDefault(size = 20) Pageable pageable`
- `BookingService`: repassa o `Pageable` para cada query do repository
- `BookingRepository`: queries com `Page<Booking>` + `countQuery` para eficiência (evita `COUNT(*)` sobre joins desnecessários)

## Diagrama: criar reserva (POST /bookings)

```mermaid
sequenceDiagram
    participant Client
    participant BookingController
    participant BookingService
    participant SlotRepo as AvailabilitySlotRepository
    participant UserRepo as UserRepository
    participant BookingRepo as BookingRepository
    participant DB as Database

    Client->>BookingController: POST /api/v1/bookings + JWT + CreateBookingDTO
    BookingController->>BookingService: createBooking(studentId, request)
    BookingService->>SlotRepo: findById(slotId)
    SlotRepo->>DB: SELECT availability_slots ...
    DB-->>SlotRepo: AvailabilitySlot
    BookingService->>UserRepo: findById(studentId)
    UserRepo->>DB: SELECT users ...
    BookingService->>BookingService: validateBookingRules
    BookingService->>SlotRepo: saveAndFlush(slot booked=true)
    SlotRepo->>DB: UPDATE availability_slots ... version check
    alt Conflito de versão
        DB-->>BookingService: OptimisticLockException
        BookingService-->>Client: 409 CONFLICT
    else Sucesso
        BookingService->>BookingRepo: save(Booking)
        BookingRepo->>DB: INSERT bookings ...
        BookingService-->>BookingController: BookingResponseDTO
        BookingController-->>Client: 201 CREATED
    end
```



## Diagrama: histórico paginado do aluno

```mermaid
sequenceDiagram
    participant Client
    participant BookingController
    participant BookingService
    participant BookingRepository
    participant DB as Database

    Client->>BookingController: GET /student/history?page=0&size=20 + JWT
    BookingController->>BookingService: getStudentBookingHistory(userId, pageable)

    par Consultas em paralelo lógico
        BookingService->>BookingRepository: findUpcomingByStudentId(id, now, pageable)
        BookingRepository->>DB: SELECT + COUNT (upcoming)
    and
        BookingService->>BookingRepository: findPastByStudentId(id, now, pageable)
        BookingRepository->>DB: SELECT + COUNT (past)
    end

    BookingService->>BookingService: mapToResponse (Page.map)
    BookingService-->>BookingController: BookingHistoryDTO(upcoming, history)
    BookingController-->>Client: 200 OK + Page metadata
```



## Diagrama: listar reservas do aluno

```mermaid
sequenceDiagram
    participant Client
    participant BookingController
    participant BookingService
    participant BookingRepository
    participant DB as Database

    Client->>BookingController: GET /api/v1/bookings/student + JWT
    BookingController->>BookingService: getStudentBookings(userId)
    BookingService->>BookingRepository: findAllByStudentId (JOIN FETCH)
    BookingRepository->>DB: SELECT bookings JOIN tutor, slot ...
    DB-->>BookingRepository: List Booking
    BookingService->>BookingService: mapToResponse
    BookingService-->>BookingController: List DTO
    BookingController-->>Client: 200 OK
```



