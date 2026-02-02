package com.example.mathmatch.modules.booking.repository;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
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
     * Busca aulas FUTURAS do aluno (Ordenadas da mais próxima para a mais distante).
     */
    @Query("SELECT b FROM Booking b " +
           "JOIN FETCH b.tutor t " +
           "JOIN FETCH t.user " +
           "JOIN FETCH b.slot s " +
           "WHERE b.student.id = :studentId " +
           "AND s.startTime >= :now " +
           "ORDER BY s.startTime ASC")  
    List<Booking> findUpcomingByStudentId(@Param("studentId") UUID studentId, 
                                          @Param("now") LocalDateTime now);

    /**
     * Busca aulas PASSADAS do aluno (Ordenadas da mais recente para a mais antiga).
     */
    @Query("SELECT b FROM Booking b " +
           "JOIN FETCH b.tutor t " +
           "JOIN FETCH t.user " +
           "JOIN FETCH b.slot s " +
           "WHERE b.student.id = :studentId " +
           "AND s.startTime < :now " + 
           "ORDER BY s.startTime DESC") 
    List<Booking> findPastByStudentId(@Param("studentId") UUID studentId, 
                                      @Param("now") LocalDateTime now);
    /**
     * Busca aulas FUTURAS do tutor.
     */
    @Query("SELECT b FROM Booking b " +
           "JOIN FETCH b.student st " +
           "JOIN FETCH b.slot s " +
           "JOIN FETCH b.tutor t " +
           "JOIN FETCH t.user tu " +
           "WHERE tu.id = :tutorUserId " +
           "AND s.startTime >= :now " +
           "ORDER BY s.startTime ASC")
    List<Booking> findUpcomingByTutorUserId(@Param("tutorUserId") UUID tutorUserId, 
                                            @Param("now") LocalDateTime now);

    /**
     * Busca aulas PASSADAS do tutor.
     */
    @Query("SELECT b FROM Booking b " +
           "JOIN FETCH b.student st " +
           "JOIN FETCH b.slot s " +
           "JOIN FETCH b.tutor t " +
           "JOIN FETCH t.user tu " +
           "WHERE tu.id = :tutorUserId " +
           "AND s.startTime < :now " +
           "ORDER BY s.startTime DESC")
    List<Booking> findPastByTutorUserId(@Param("tutorUserId") UUID tutorUserId, 
                                        @Param("now") LocalDateTime now); 
   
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


