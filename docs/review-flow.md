# Domínio: Avaliações (Reviews)

Avaliações de aulas **após o término** da reserva, vinculadas ao **booking**. Atualizam **média** e **quantidade** de reviews no `TutorProfile`. Listagem pública de reviews por tutor é paginada; na configuração atual de segurança, rotas fora de `permitAll` exigem **JWT** (incluindo `GET /api/v1/reviews/tutor/{id}`).

## Endpoints (`/api/v1/reviews`)

| Método | Caminho | Papel / Auth | Descrição |
|--------|---------|----------------|-----------|
| POST | `/` | `STUDENT` | Cria avaliação para um `bookingId` (nota + comentário opcional) |
| GET | `/tutor/{tutorId}` | Autenticado (regra global) | Página de reviews do tutor (`createdAt` desc, default size 10) |

- **Controller:** `modules.review.controller.ReviewController`
- **Service:** `modules.review.service.ReviewService`
- **Persistência:** `ReviewRepository` → `reviews` (via entidade `Review` ligada a `Booking`), `BookingRepository`, `TutorProfileRepository`

## Regras de negócio

- Só o **aluno da reserva** pode avaliar (`studentId` do JWT = aluno do booking); caso contrário **403**.
- Booking deve estar **CONFIRMED**; senão **400**.
- Só é permitido avaliar **após** `slot.endTime` no passado; senão **400**.
- **Uma avaliação por booking**; tentativa duplicada → **409 CONFLICT**.
- Após salvar, recalcula-se média (uma casa decimal) e `reviewCount` no tutor.

## Cache

- Listagem paginada de reviews **não** é cacheada em Redis (`Page` + serialização Jackson do cache não é segura com Spring Data 4).
- `createReview` mantém `@CacheEvict` apenas do cache `tutors` para o `tutorId` afetado (média/contagem mudam no perfil).

## Diagrama: criar avaliação

```mermaid
sequenceDiagram
    participant Client
    participant ReviewController
    participant ReviewService
    participant BookingRepo as BookingRepository
    participant ReviewRepo as ReviewRepository
    participant TutorRepo as TutorProfileRepository

    Client->>ReviewController: POST /api/v1/reviews + JWT + CreateReviewDTO
    ReviewController->>ReviewService: createReview(studentId, dto)
    ReviewService->>BookingRepo: findById(bookingId)
    ReviewService->>ReviewService: validateReviewRules (aluno, status, fim da aula)
    ReviewService->>ReviewRepo: existsByBookingId?
    ReviewService->>ReviewRepo: save(Review)
    ReviewService->>ReviewService: updateTutorReputation(tutorId)
    ReviewService->>TutorRepo: save (averageRating, reviewCount)
    ReviewController-->>Client: 201 CREATED
```
