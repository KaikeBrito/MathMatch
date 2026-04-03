# Domínio: Gamificação (Achievements)

Conquistas do aluno baseadas em **aulas concluídas** e **horas estudadas**, calculadas a partir de reservas **CONFIRMADAS** cujo **horário de término já passou**. Não há controller REST dedicado: a **leitura** exposta ao cliente ocorre dentro do **dashboard do aluno** (`GET /api/v1/students/me/dashboard`).

## Modelo de dados

| Tabela / entidade | Papel |
|-------------------|--------|
| `achievement_definitions` | Catálogo de conquistas (`code`, nome, descrição, `criteria_type`, `threshold`, `active`) |
| `student_achievements` | Conquistas já concedidas ao aluno (join com definição) |
| `booking_completion_events` | Checkpoint **idempotente** por `booking_id` — evita reprocessar a mesma aula |

Tipos de critério (`AchievementCriteriaType`): por exemplo **aulas concluídas** e **horas estudadas**, comparados ao `threshold` da definição.

## Processamento em lote (scheduler)

- **Classe:** `GamificationScheduler` — `@Scheduled(fixedRate = 120000)` (a cada 2 minutos), **desativado no profile `test`** (`@Profile("!test")`).
- **Serviço:** `GamificationService.processCompletedLessonsBatch(limit)` busca reservas concluídas ainda não “marcadas”, grava `BookingCompletionEvent` e chama `evaluateAndGrantAchievements` para o aluno.

Fluxo de concessão:

1. Para cada booking candidato, se já existir evento para esse `booking_id`, ignora.
2. Persiste o evento e recalcula totais do aluno (`countCompletedLessonsByStudent`, `sumCompletedHoursByStudent`).
3. Para cada definição ativa do tipo correspondente, se o total ≥ `threshold` e ainda não houver `StudentAchievement` para aquele par (aluno + conquista), **insere** a conquista.

Se não existir `StudentProfile` para o `user_id` do aluno (bases antigas), a avaliação retorna sem erro; o perfil pode ser criado quando o aluno acessar o dashboard.

## Componentes

- **Serviços:** `GamificationService`, `GamificationScheduler`
- **Repositórios:** `AchievementDefinitionRepository`, `StudentAchievementRepository`, `BookingCompletionEventRepository`, `BookingRepository`, `StudentProfileRepository`

## Diagrama: tick do scheduler

```mermaid
sequenceDiagram
    participant Scheduler as GamificationScheduler
    participant GS as GamificationService
    participant BookingRepo as BookingRepository
    participant EventRepo as BookingCompletionEventRepository
    participant AchRepo as StudentAchievementRepository
    participant DefRepo as AchievementDefinitionRepository

    Scheduler->>GS: processCompletedLessonsBatch(200)
    GS->>BookingRepo: findUnprocessedCompletedBookings(now, limit)
    loop para cada booking
        GS->>EventRepo: existsByBookingId?
        alt não processado
            GS->>EventRepo: save(BookingCompletionEvent)
            GS->>GS: evaluateAndGrantAchievements(studentId)
            GS->>DefRepo: find active by criteria type
            GS->>AchRepo: exists / save StudentAchievement
        end
    end
```
