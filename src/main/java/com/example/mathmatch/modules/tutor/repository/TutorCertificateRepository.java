package com.example.mathmatch.modules.tutor.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.mathmatch.modules.tutor.model.TutorCertificate;

@Repository
public interface TutorCertificateRepository extends JpaRepository<TutorCertificate, UUID> {

    List<TutorCertificate> findAllByTutorIdOrderByUploadedAtDesc(UUID tutorId);

    long countByTutorId(UUID tutorId);
}
