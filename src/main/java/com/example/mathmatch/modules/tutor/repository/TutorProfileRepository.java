package com.example.mathmatch.modules.tutor.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

import com.example.mathmatch.modules.tutor.model.TutorProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface TutorProfileRepository extends JpaRepository<TutorProfile, UUID> {

	Optional<TutorProfile> findByUserId(UUID userId);
	
	@Query("SELECT t FROM TutorProfile t " +
		       "JOIN t.subjects s " +
		       "WHERE t.verified = true " +
		       "AND (:subject IS NULL OR LOWER(s) LIKE LOWER(CONCAT('%', :subject, '%'))) " +
		       "AND (:maxPrice IS NULL OR t.hourlyRateCents <= :maxPrice)")
		Page<TutorProfile> searchTutors(
		        @Param("subject") String subject, 
		        @Param("maxPrice") Integer maxPrice, 
		        Pageable pageable
		);
	
	@Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE TutorProfile t SET t.balanceCents = t.balanceCents + :amount WHERE t.id = :userId")
    void incrementBalance(@Param("userId") UUID userId, @Param("amount") Integer amount);
	
}
