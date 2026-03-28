# Domínio: Agendamentos (Bookings)

Criação de reserva a partir de um slot de disponibilidade, listagens por aluno/tutor, histórico (futuras/passadas) e entrada na sala (credenciais de vídeo).

## Endpoints principais

| Método | Caminho | Papel | Descrição |
|--------|---------|-------|-----------|
| POST | `/api/v1/bookings` | STUDENT | Cria reserva para um `slotId` |
| GET | `/api/v1/bookings/student` | STUDENT | Lista reservas do aluno |
| GET | `/api/v1/bookings/student/history` | STUDENT | Histórico particionado |
| GET | `/api/v1/bookings/tutor` | TUTOR | Agenda do tutor |
| GET | `/api/v1/bookings/tutor/history` | TUTOR | Histórico do tutor |
| GET | `/api/v1/bookings/{id}/join` | Autenticado | Credenciais LiveKit / sala |

- **Controller:** `modules.booking.controller.BookingController`
- **Serviços:** `BookingService` (CRUD de reserva), `MeetingOrchestratorService` (join)
- **Persistência:** `BookingRepository`, `AvailabilitySlotRepository`, `UserRepository` → `bookings`, `availability_slots`, `users`

## Regras de concorrência

`AvailabilitySlot` usa **versionamento otimista** (`@Version`). Em disputa pelo mesmo slot, o `BookingService` converte `ObjectOptimisticLockingFailureException` em resposta **409 CONFLICT**.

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
