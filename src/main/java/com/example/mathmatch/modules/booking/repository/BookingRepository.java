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

    @Query("SELECT b FROM Booking b " +
           "JOIN FETCH b.tutor t " +
           "JOIN FETCH t.user " +
           "JOIN FETCH b.slot " +
           "WHERE b.student.id = :studentId " +
           "ORDER BY b.slot.startTime DESC")
    List<Booking> findAllByStudentId(@Param("studentId") UUID studentId);

    @Query("SELECT b FROM Booking b " +
           "JOIN FETCH b.student s " +
           "JOIN FETCH b.slot " +
           "WHERE b.tutor.id = :tutorId " +
           "ORDER BY b.slot.startTime ASC")
    List<Booking> findAllByTutorId(@Param("tutorId") UUID tutorId);

    boolean existsBySlotId(UUID slotId);
    
    @Query("SELECT b FROM Booking b JOIN FETCH b.slot WHERE b.id = :id")
    Optional<Booking> findByIdWithSlot(@Param("id") UUID id);
    
    List<Booking> findAllByStatusAndCreatedAtBefore(BookingStatus status, LocalDateTime dateTime);

    List<Booking> findAllByStatusAndSlotStartTimeBetween(BookingStatus status, LocalDateTime start, LocalDateTime end);
    
    @Query("SELECT CASE WHEN COUNT(b) > 0 THEN true ELSE false END FROM Booking b WHERE b.student.id = :studentId AND b.tutor.id = :tutorId")
    boolean existsByStudentAndTutor(UUID studentId, UUID tutorId);
}
