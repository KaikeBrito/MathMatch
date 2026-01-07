package com.example.mathmatch.modules.review.repository;

import com.example.mathmatch.modules.review.model.Review;

import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface ReviewRepository extends JpaRepository<Review, UUID> {
    boolean existsByBookingId(UUID bookingId);
    
    @Query("SELECT AVG(r.rating) FROM Review r WHERE r.booking.tutor.id = :tutorId")
    Double calculateAverageRating(@Param("tutorId") UUID tutorId);
    
    Integer countByBooking_Tutor_Id(UUID tutorId);
    
    Page<Review> findAllByBooking_Tutor_UserId(UUID tutorId, org.springframework.data.domain.Pageable pageable);
}