package com.example.mathmatch.modules.gamification.repository;

import com.example.mathmatch.modules.gamification.model.StudentAchievement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface StudentAchievementRepository extends JpaRepository<StudentAchievement, UUID> {

    boolean existsByStudentIdAndAchievementId(UUID studentId, UUID achievementId);

    @Query("SELECT sa FROM StudentAchievement sa " +
           "JOIN FETCH sa.achievement a " +
           "WHERE sa.student.id = :studentId " +
           "ORDER BY sa.earnedAt DESC")
    List<StudentAchievement> findAllByStudentIdWithAchievement(@Param("studentId") UUID studentId);
}

