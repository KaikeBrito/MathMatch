package com.example.mathmatch.modules.tutor.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TutorProfileRepository extends JpaRepository<TutorProfile, UUID> {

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
}
