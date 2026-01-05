package com.example.mathmatch.modules.tutor.repository;

import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AvailabilitySlotRepository extends JpaRepository<AvailabilitySlot, UUID> {

    List<AvailabilitySlot> findAllByTutorUserIdAndStartTimeAfterOrderByStartTime(UUID tutorId, LocalDateTime now);

    Optional<AvailabilitySlot> findByIdAndTutorUserId(UUID id, UUID tutorId);
    
    @Query("SELECT COUNT(s) > 0 FROM AvailabilitySlot s " +
           "WHERE s.tutor.userId = :tutorId " +
           "AND s.startTime < :end " +
           "AND s.endTime > :start")
    boolean existsOverlappingSlot(@Param("tutorId") UUID tutorId, 
                                  @Param("start") LocalDateTime start, 
                                  @Param("end") LocalDateTime end);
}
