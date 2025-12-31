package com.example.mathmatch.modules.tutor.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.mathmatch.modules.tutor.model.TutorProfile;

public interface TutorProfileRepository extends JpaRepository<TutorProfile, UUID> {

}
