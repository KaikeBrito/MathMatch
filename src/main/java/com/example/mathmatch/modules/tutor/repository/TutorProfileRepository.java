package com.example.mathmatch.modules.tutor.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.model.VerificationStatus;


@Repository
public interface TutorProfileRepository extends JpaRepository<TutorProfile, UUID> {

    Optional<TutorProfile> findByUserId(UUID userId);
  
    @Query(value = "SELECT DISTINCT t FROM TutorProfile t " +
            "JOIN t.subjects s " +
            "WHERE t.verificationStatus = com.example.mathmatch.modules.tutor.model.VerificationStatus.APPROVED " +
            "AND (:subject IS NULL OR LOWER(CAST(s.name AS string)) LIKE LOWER(CONCAT('%', CAST(:subject AS string), '%'))) " +
            "AND (:maxPrice IS NULL OR t.hourlyRateCents <= :maxPrice)",
            countQuery = "SELECT COUNT(DISTINCT t) FROM TutorProfile t " +
            "JOIN t.subjects s " +
            "WHERE t.verificationStatus = com.example.mathmatch.modules.tutor.model.VerificationStatus.APPROVED " +
            "AND (:subject IS NULL OR LOWER(CAST(s.name AS string)) LIKE LOWER(CONCAT('%', CAST(:subject AS string), '%'))) " +
            "AND (:maxPrice IS NULL OR t.hourlyRateCents <= :maxPrice)")
    Page<TutorProfile> searchTutors(
            @Param("subject") String subject, 
            @Param("maxPrice") Integer maxPrice, 
            Pageable pageable
    );

    @Query("SELECT t FROM TutorProfile t " +
           "WHERE t.verificationStatus = com.example.mathmatch.modules.tutor.model.VerificationStatus.APPROVED " +
           "ORDER BY t.averageRating DESC, t.reviewCount DESC")
    Page<TutorProfile> findFeatured(Pageable pageable);

    Page<TutorProfile> findByVerificationStatus(VerificationStatus status, Pageable pageable);
    
}