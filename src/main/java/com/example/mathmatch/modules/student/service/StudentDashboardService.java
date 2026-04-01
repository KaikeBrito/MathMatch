package com.example.mathmatch.modules.student.service;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.gamification.service.GamificationService;
import com.example.mathmatch.modules.student.dto.*;
import com.example.mathmatch.modules.student.model.StudentProfile;
import com.example.mathmatch.modules.student.repository.StudentProfileRepository;
import com.example.mathmatch.modules.tutor.repository.SubjectRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StudentDashboardService {

    private final StudentProfileRepository studentProfileRepository;
    private final BookingRepository bookingRepository;
    private final TutorProfileRepository tutorProfileRepository;
    private final GamificationService gamificationService;
    private final SubjectRepository subjectRepository;

    @Transactional
    public StudentProfile getOrCreateProfile(User currentUser) {
        UUID userId = currentUser.getId();
        return studentProfileRepository.findById(userId)
                .orElseGet(() -> studentProfileRepository.save(StudentProfile.builder()
                        .user(currentUser)
                        .grade(null)
                        .build()));
    }

    @Transactional(readOnly = true)
    public StudentDashboardResponseDTO getMyDashboard(User currentUser) {
        StudentProfile profile = studentProfileRepository.findById(currentUser.getId()).orElse(null);
        String grade = profile != null ? profile.getGrade() : null;

        LocalDateTime now = LocalDateTime.now();
        long lessons = bookingRepository.countCompletedLessonsByStudent(currentUser.getId(), now);
        double hours = bookingRepository.sumCompletedHoursByStudent(currentUser.getId(), now);

        DateTimeFormatter formatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
        List<AchievementDTO> achievements = gamificationService.getStudentAchievements(currentUser.getId()).stream()
                .map(sa -> AchievementDTO.builder()
                        .code(sa.getAchievement().getCode())
                        .name(sa.getAchievement().getName())
                        .description(sa.getAchievement().getDescription())
                        .earnedAt(sa.getEarnedAt() != null ? sa.getEarnedAt().format(formatter) : null)
                        .build())
                .toList();

        List<TutorCardDTO> featuredTutors = tutorProfileRepository.findFeatured(PageRequest.of(0, 6))
                .map(t -> TutorCardDTO.builder()
                        .id(t.getId())
                        .name(t.getUser().getName())
                        .photoUrl(t.getPhotoUrl())
                        .rating(t.getAverageRating())
                        .reviews(t.getReviewCount())
                        .subjects(t.getSubjects() != null ? t.getSubjects().stream().map(s -> s.getName()).toList() : List.of())
                        .build())
                .toList();

        return StudentDashboardResponseDTO.builder()
                .name(currentUser.getName())
                .grade(grade)
                .stats(StudentStatsDTO.builder()
                        .lessons(lessons)
                        .hours(hours)
                        .achievements(achievements)
                        .build())
                .recommendedTutors(featuredTutors)
                .build();
    }

    @Transactional(readOnly = true)
    public StudentSubjectsResponseDTO getMySubjects(User currentUser) {
        StudentProfile profile = studentProfileRepository.findById(currentUser.getId())
                .orElse(null);
        if (profile == null || profile.getSubjectsInterest() == null) {
            return StudentSubjectsResponseDTO.builder().subjects(List.of()).build();
        }
        return StudentSubjectsResponseDTO.builder()
                .subjects(profile.getSubjectsInterest().stream().map(s -> s.getName()).sorted().toList())
                .build();
    }

    @Transactional(readOnly = true)
    public StudentProfileResponseDTO getMyProfile(User currentUser) {
        StudentProfile profile = studentProfileRepository.findById(currentUser.getId()).orElse(null);
        if (profile == null) {
            return StudentProfileResponseDTO.builder()
                    .grade(null)
                    .subjectsInterest(List.of())
                    .build();
        }
        return StudentProfileResponseDTO.builder()
                .grade(profile.getGrade())
                .subjectsInterest(
                        profile.getSubjectsInterest() != null
                                ? profile.getSubjectsInterest().stream().map(s -> s.getName()).sorted().toList()
                                : List.of()
                )
                .build();
    }

    @Transactional
    public StudentProfileResponseDTO updateMyProfile(User currentUser, UpdateStudentProfileRequestDTO request) {
        StudentProfile profile = getOrCreateProfile(currentUser);

        if (request.grade() != null) {
            profile.setGrade(request.grade());
        }

        if (request.subjectsInterest() != null) {
            if (request.subjectsInterest().isEmpty()) {
                profile.setSubjectsInterest(Set.of());
            } else {
                var found = subjectRepository.findAllByNameIn(request.subjectsInterest());
                if (found.size() != request.subjectsInterest().size()) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Uma ou mais matérias enviadas não existem no catálogo."
                    );
                }
                profile.setSubjectsInterest(found);
            }
        }

        studentProfileRepository.save(profile);
        return getMyProfile(currentUser);
    }
}

