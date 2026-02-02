package com.example.mathmatch.modules.tutor.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.mathmatch.modules.tutor.model.Subject;

public interface SubjectRepository extends JpaRepository<Subject, Long> {
    Set<Subject> findAllByNameIn(List<String> names);
    Optional<Subject> findByName(String name);
}