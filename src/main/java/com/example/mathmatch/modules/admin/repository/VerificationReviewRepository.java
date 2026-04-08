package com.example.mathmatch.modules.admin.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.mathmatch.modules.admin.model.VerificationReview;

@Repository
public interface VerificationReviewRepository extends JpaRepository<VerificationReview, UUID> {

    List<VerificationReview> findAllByTutorIdOrderByReviewedAtDesc(UUID tutorId);
}
