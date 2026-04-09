package com.example.mathmatch.modules.booking.repository;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BookingRepository extends JpaRepository<Booking, UUID> {

    /**
     * Busca reservas do ALUNO.
     * Traz Tutor, User e Slot em uma única query.
     */
    @Query("SELECT b FROM Booking b " +
           "JOIN FETCH b.tutor t " +
           "JOIN FETCH t.user " +
           "JOIN FETCH b.slot " +
           "WHERE b.student.id = :studentId " +
           "ORDER BY b.slot.startTime DESC")
    List<Booking> findAllByStudentId(@Param("studentId") UUID studentId);

    /**
     * Busca reservas do TUTOR (Usando o ID de Login/User).
     * Essa é a query principal para o Dashboard do Tutor.
     */
    @Query("SELECT b FROM Booking b " +
           "JOIN FETCH b.student st " +
           "JOIN FETCH b.slot s " +
           "JOIN FETCH b.tutor t " +
           "JOIN FETCH t.user tu " +
           "WHERE tu.id = :tutorUserId " +
           "ORDER BY s.startTime DESC")
    List<Booking> findAllByTutorUserId(@Param("tutorUserId") UUID tutorUserId);

    /**
     * Verifica disponibilidade de horário de forma rápida.
     * Não precisa de JOIN FETCH pois retorna apenas boolean.
     */
    boolean existsBySlotId(UUID slotId);

    /**
     * Busca para detalhes de uma reserva específica.
     */
    @Query("SELECT b FROM Booking b JOIN FETCH b.slot WHERE b.id = :id")
    Optional<Booking> findByIdWithSlot(@Param("id") UUID id);

    /**
     * Query Otimizada para o ReminderService.
     * Filtra status, janela de tempo E se o lembrete já foi enviado.
     */
    @Query("SELECT b FROM Booking b " +
           "JOIN FETCH b.student s " +
           "JOIN FETCH b.slot sl " +
           "WHERE b.status = :status " +
           "AND sl.startTime BETWEEN :start AND :end " +
           "AND b.reminderSent = false")
    List<Booking> findAllByStatusAndSlotStartTimeBetweenAndReminderSentFalse(
            @Param("status") BookingStatus status,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    /**
     * Query Otimizada para o CleanupService.
     * Busca reservas 'pendentes' antigas para cancelamento.
     */
    List<Booking> findAllByStatusAndCreatedAtBefore(BookingStatus status, LocalDateTime dateTime);

    /**
     * Busca aulas FUTURAS do aluno (paginado). Sem JOIN FETCH: Hibernate não suporta FETCH + Page de forma segura;
     * associações são carregadas lazy dentro da transação de leitura do serviço.
     */
    @Query(value = "SELECT b FROM Booking b " +
           "JOIN b.tutor t " +
           "JOIN t.user " +
           "JOIN b.slot s " +
           "WHERE b.student.id = :studentId " +
           "AND s.startTime >= :now",
           countQuery = "SELECT COUNT(b) FROM Booking b JOIN b.slot s WHERE b.student.id = :studentId AND s.startTime >= :now")
    Page<Booking> findUpcomingByStudentId(@Param("studentId") UUID studentId,
                                          @Param("now") LocalDateTime now,
                                          Pageable pageable);
    
    /**
     * Próxima aula do aluno (apenas confirmadas/pagas). JOIN sem FETCH para compatibilidade com Pageable/limit.
     */
    @Query("SELECT b FROM Booking b " +
           "JOIN b.tutor t " +
           "JOIN t.user " +
           "JOIN b.slot s " +
           "WHERE b.student.id = :studentId " +
           "AND b.status = com.example.mathmatch.modules.booking.model.BookingStatus.CONFIRMED " +
           "AND s.startTime >= :now " +
           "ORDER BY s.startTime ASC")
    List<Booking> findUpcomingConfirmedByStudentId(@Param("studentId") UUID studentId,
                                                   @Param("now") LocalDateTime now,
                                                   org.springframework.data.domain.Pageable pageable);

    /**
     * Busca aulas PASSADAS do aluno (paginado). Sem JOIN FETCH (ver findUpcomingByStudentId).
     */
    @Query(value = "SELECT b FROM Booking b " +
           "JOIN b.tutor t " +
           "JOIN t.user " +
           "JOIN b.slot s " +
           "WHERE b.student.id = :studentId " +
           "AND s.startTime < :now",
           countQuery = "SELECT COUNT(b) FROM Booking b JOIN b.slot s WHERE b.student.id = :studentId AND s.startTime < :now")
    Page<Booking> findPastByStudentId(@Param("studentId") UUID studentId,
                                      @Param("now") LocalDateTime now,
                                      Pageable pageable);

    /**
     * Contagem de aulas concluídas por tempo (CONFIRMED + slot.endTime < now).
     */
    @Query("SELECT COUNT(b) FROM Booking b " +
           "JOIN b.slot s " +
           "WHERE b.student.id = :studentId " +
           "AND b.status = com.example.mathmatch.modules.booking.model.BookingStatus.CONFIRMED " +
           "AND s.endTime < :now")
    long countCompletedLessonsByStudent(@Param("studentId") UUID studentId, @Param("now") LocalDateTime now);

    /**
     * Soma de horas estudadas: soma de (end-start) em horas para aulas concluídas por tempo.
     * Implementação nativa para Postgres (EXTRACT(EPOCH FROM interval)).
     */
    @Query(value = """
            SELECT COALESCE(SUM(EXTRACT(EPOCH FROM (s.end_time - s.start_time)) / 3600.0), 0)
            FROM bookings b
            JOIN availability_slots s ON s.id = b.slot_id
            WHERE b.student_id = :studentId
              AND b.status = 'CONFIRMED'
              AND s.end_time < :now
            """, nativeQuery = true)
    double sumCompletedHoursByStudent(@Param("studentId") UUID studentId, @Param("now") LocalDateTime now);

    /**
     * Lista de bookings que já terminaram (por tempo), ainda não processadas pelo motor de gamificação.
     */
    @Query(value = """
            SELECT b.*
            FROM bookings b
            JOIN availability_slots s ON s.id = b.slot_id
            LEFT JOIN booking_completion_events e ON e.booking_id = b.id
            WHERE b.status = 'CONFIRMED'
              AND s.end_time < :now
              AND e.booking_id IS NULL
            ORDER BY s.end_time ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<Booking> findUnprocessedCompletedBookings(@Param("now") LocalDateTime now, @Param("limit") int limit);
    /**
     * Busca aulas FUTURAS do tutor (paginado). Sem JOIN FETCH.
     */
    @Query(value = "SELECT b FROM Booking b " +
           "JOIN b.student st " +
           "JOIN b.slot s " +
           "JOIN b.tutor t " +
           "JOIN t.user tu " +
           "WHERE tu.id = :tutorUserId " +
           "AND s.startTime >= :now",
           countQuery = "SELECT COUNT(b) FROM Booking b JOIN b.slot s JOIN b.tutor t JOIN t.user tu WHERE tu.id = :tutorUserId AND s.startTime >= :now")
    Page<Booking> findUpcomingByTutorUserId(@Param("tutorUserId") UUID tutorUserId,
                                            @Param("now") LocalDateTime now,
                                            Pageable pageable);

    /**
     * Busca aulas PASSADAS do tutor (paginado). Sem JOIN FETCH.
     */
    @Query(value = "SELECT b FROM Booking b " +
           "JOIN b.student st " +
           "JOIN b.slot s " +
           "JOIN b.tutor t " +
           "JOIN t.user tu " +
           "WHERE tu.id = :tutorUserId " +
           "AND s.startTime < :now",
           countQuery = "SELECT COUNT(b) FROM Booking b JOIN b.slot s JOIN b.tutor t JOIN t.user tu WHERE tu.id = :tutorUserId AND s.startTime < :now")
    Page<Booking> findPastByTutorUserId(@Param("tutorUserId") UUID tutorUserId,
                                        @Param("now") LocalDateTime now,
                                        Pageable pageable);
   
    /**
     * Verifica se já houve interação anterior entre aluno e tutor.
     * Útil para regras de negócio (ex: permitir avaliação).
     */
    @Query("SELECT CASE WHEN COUNT(b) > 0 THEN true ELSE false END " +
    		"FROM Booking b WHERE b.student.id = :studentId AND b.tutor.id = :tutorId")
    boolean existsByStudentAndTutor(@Param("studentId") UUID studentId, @Param("tutorId") UUID tutorId);
    
    @Query("SELECT CASE WHEN COUNT(b) > 0 THEN true ELSE false END " +
    		"FROM Booking b " +
    		"WHERE ((b.student.id = :user1 AND b.tutor.user.id = :user2) " +
    		"    OR (b.student.id = :user2 AND b.tutor.user.id = :user1)) " +
    		"AND b.status IN ('CONFIRMED', 'PENDING_PAYMENT', 'COMPLETED')")
    boolean hasActiveInteraction(@Param("user1") UUID user1, @Param("user2") UUID user2);
}


