# Domínio: Gamificação (Achievements)

Conquistas do aluno baseadas em **aulas concluídas** e **horas estudadas**, calculadas a partir de reservas **CONFIRMADAS** cujo **horário de término já passou**. Não há controller REST dedicado: a **leitura** exposta ao cliente ocorre dentro do **dashboard do aluno** (`GET /api/v1/students/me/dashboard`).

---

## Modelo de dados

| Tabela / entidade | Papel |
|-------------------|--------|
| `achievement_definitions` | Catálogo de conquistas (`code`, nome, descrição, `criteria_type`, `threshold`, `active`) |
| `student_achievements` | Conquistas já concedidas ao aluno (join com definição) |
| `booking_completion_events` | Checkpoint **idempotente** por `booking_id` — evita reprocessar a mesma aula |

Tipos de critério (`AchievementCriteriaType`): por exemplo **aulas concluídas** e **horas estudadas**, comparados ao `threshold` da definição.

## Processamento em lote (scheduler)

- **Classe:** `GamificationScheduler` — `@Scheduled(fixedRate = 120000)` (a cada 2 minutos), **desativado no profile `test`** (`@Profile("!test")`).
- **Lock distribuído:** `@SchedulerLock(name = "gamification_tick", lockAtMostFor = "2m", lockAtLeastFor = "30s")` — garante que, em deploys multi-instância, apenas um nodo executa o tick a cada ciclo. O lock é gerenciado pelo ShedLock via tabela `shedlock` no PostgreSQL (detalhes em `config-infra.md`).
- **Serviço:** `GamificationService.processCompletedLessonsBatch(limit)` busca reservas concluídas ainda não "marcadas" e delega o processamento individual para `processSingleBooking()`.

## Isolamento de transações por booking

Antes da auditoria de robustez, o método `processCompletedLessonsBatch` rodava todos os bookings dentro de uma **única transação**. Se o processamento do booking #50 falhasse, todos os 49 anteriores (já processados com sucesso) tinham o commit revertido pelo rollback.

Agora, cada booking é processado em uma **transação independente**:

```java
@Transactional(readOnly = true)
public void processCompletedLessonsBatch(int limit) {
    List<Object[]> rows = bookingRepository.findUnprocessed(...);
    for (Object[] row : rows) {
        try {
            processSingleBooking(bookingId, studentId, now);
        } catch (Exception e) {
            log.error("Falha ao processar booking {}: {}", bookingId, e.getMessage());
        }
    }
}

@Transactional(propagation = Propagation.REQUIRES_NEW)
public void processSingleBooking(UUID bookingId, UUID studentId, LocalDateTime now) {
    // Grava BookingCompletionEvent + avalia conquistas
}
```

**Comportamento resultante:**
- O método externo (`processCompletedLessonsBatch`) é `readOnly = true` — apenas lê a lista de candidatos.
- Cada chamada a `processSingleBooking` abre uma nova transação (`REQUIRES_NEW`). Se falhar, apenas aquele booking tem rollback; os demais continuam.
- Falhas individuais são logadas e puladas, sem interromper o batch.
- Na próxima execução do scheduler, bookings que falharam serão retentados automaticamente (pois o `BookingCompletionEvent` não foi gravado).

## Fluxo de concessão

1. Para cada booking candidato, se já existir evento para esse `booking_id`, ignora (idempotência).
2. Persiste o evento e recalcula totais do aluno (`countCompletedLessonsByStudent`, `sumCompletedHoursByStudent`).
3. Para cada definição ativa do tipo correspondente, se o total ≥ `threshold` e ainda não houver `StudentAchievement` para aquele par (aluno + conquista), **insere** a conquista.

Se não existir `StudentProfile` para o `user_id` do aluno (bases antigas), a avaliação retorna sem erro; o perfil pode ser criado quando o aluno acessar o dashboard.

## Componentes

- **Serviços:** `GamificationService`, `GamificationScheduler`
- **Repositórios:** `AchievementDefinitionRepository`, `StudentAchievementRepository`, `BookingCompletionEventRepository`, `BookingRepository`, `StudentProfileRepository`

## Diagrama: tick do scheduler (com isolamento e ShedLock)

```mermaid
sequenceDiagram
    participant Lock as ShedLock (PostgreSQL)
    participant Scheduler as GamificationScheduler
    participant GS as GamificationService
    participant BookingRepo as BookingRepository
    participant EventRepo as BookingCompletionEventRepository
    participant AchRepo as StudentAchievementRepository
    participant DefRepo as AchievementDefinitionRepository

    Scheduler->>Lock: Tentar adquirir lock "gamification_tick"
    alt Lock ocupado (outra instância)
        Lock-->>Scheduler: Lock não adquirido → skip
    else Lock adquirido
        Lock-->>Scheduler: OK

        Scheduler->>GS: processCompletedLessonsBatch(200)
        GS->>BookingRepo: findUnprocessedCompletedBookings(now, limit)

        loop Para cada booking (transação independente)
            Note over GS: @Transactional(REQUIRES_NEW)
            GS->>EventRepo: existsByBookingId?
            alt Não processado
                GS->>EventRepo: save(BookingCompletionEvent)
                GS->>GS: evaluateAndGrantAchievements(studentId)
                GS->>DefRepo: find active by criteria type
                GS->>AchRepo: exists / save StudentAchievement
                Note over GS: COMMIT individual
            end
            alt Erro no booking
                Note over GS: ROLLBACK apenas deste booking
                GS->>GS: log.error + continue
            end
        end

        Scheduler->>Lock: Liberar lock
    end
```
