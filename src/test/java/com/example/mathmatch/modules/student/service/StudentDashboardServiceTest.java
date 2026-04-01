package com.example.mathmatch.modules.student.service;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.gamification.model.AchievementDefinition;
import com.example.mathmatch.modules.gamification.model.StudentAchievement;
import com.example.mathmatch.modules.gamification.service.GamificationService;
import com.example.mathmatch.modules.student.dto.StudentDashboardResponseDTO;
import com.example.mathmatch.modules.student.dto.StudentSubjectsResponseDTO;
import com.example.mathmatch.modules.student.dto.StudentProfileResponseDTO;
import com.example.mathmatch.modules.student.dto.UpdateStudentProfileRequestDTO;
import com.example.mathmatch.modules.student.model.StudentProfile;
import com.example.mathmatch.modules.student.repository.StudentProfileRepository;
import com.example.mathmatch.modules.tutor.model.Subject;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.SubjectRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentDashboardServiceTest {

    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private TutorProfileRepository tutorProfileRepository;
    @Mock private GamificationService gamificationService;
    @Mock private SubjectRepository subjectRepository;

    @InjectMocks
    private StudentDashboardService service;

    @Test
    @DisplayName("GET profile: deve retornar grade e subjects ordenadas")
    void shouldGetMyProfile() {
        UUID studentId = UUID.randomUUID();
        User student = User.builder().id(studentId).build();
        StudentProfile profile = StudentProfile.builder()
                .user(student)
                .grade("EM3")
                .subjectsInterest(Set.of(
                        Subject.builder().name("Física").build(),
                        Subject.builder().name("Matemática").build()
                ))
                .build();

        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.of(profile));

        StudentProfileResponseDTO res = service.getMyProfile(student);

        assertEquals("EM3", res.grade());
        assertEquals(List.of("Física", "Matemática"), res.subjectsInterest());
    }

    @Test
    @DisplayName("PATCH profile: deve atualizar grade e subjects quando catálogo existir")
    void shouldUpdateMyProfileWithValidSubjects() {
        UUID studentId = UUID.randomUUID();
        User student = User.builder().id(studentId).build();

        StudentProfile profile = StudentProfile.builder().user(student).grade(null).build();
        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.of(profile));
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(i -> i.getArgument(0));

        var request = new UpdateStudentProfileRequestDTO("EM2", List.of("Matemática"));
        when(subjectRepository.findAllByNameIn(eq(request.subjectsInterest())))
                .thenReturn(Set.of(Subject.builder().name("Matemática").build()));

        StudentProfileResponseDTO res = service.updateMyProfile(student, request);

        assertEquals("EM2", res.grade());
        assertEquals(List.of("Matemática"), res.subjectsInterest());
        verify(studentProfileRepository).save(profile);
    }

    @Test
    @DisplayName("PATCH profile: deve falhar com 400 quando houver matéria fora do catálogo")
    void shouldFailUpdateMyProfileWhenSubjectMissing() {
        UUID studentId = UUID.randomUUID();
        User student = User.builder().id(studentId).build();

        StudentProfile profile = StudentProfile.builder().user(student).build();
        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.of(profile));

        var request = new UpdateStudentProfileRequestDTO(null, List.of("Matemática", "Inexistente"));
        when(subjectRepository.findAllByNameIn(eq(request.subjectsInterest())))
                .thenReturn(Set.of(Subject.builder().name("Matemática").build()));

        assertThrows(ResponseStatusException.class, () -> service.updateMyProfile(student, request));
    }

    @Test
    @DisplayName("GET dashboard: deve montar stats, achievements e tutores (inclui subject null)")
    void shouldGetMyDashboard() {
        UUID studentId = UUID.randomUUID();
        User student = User.builder().id(studentId).name("Aluno").build();

        // profile presente com grade
        StudentProfile profile = StudentProfile.builder().user(student).grade("EM3").build();
        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.of(profile));

        when(bookingRepository.countCompletedLessonsByStudent(eq(studentId), any())).thenReturn(2L);
        when(bookingRepository.sumCompletedHoursByStudent(eq(studentId), any())).thenReturn(1.5);

        AchievementDefinition def = AchievementDefinition.builder()
                .code("FIRST_LESSON")
                .name("Primeira aula")
                .description("Fez a primeira aula")
                .build();
        StudentAchievement sa = StudentAchievement.builder().achievement(def).earnedAt(null).build();
        when(gamificationService.getStudentAchievements(studentId)).thenReturn(List.of(sa));

        // featured tutor sem subjects (null -> List.of())
        TutorProfile tutor = TutorProfile.builder()
                .id(UUID.randomUUID())
                .user(User.builder().name("Tutor").build())
                .subjects(null)
                .averageRating(4.8)
                .reviewCount(10)
                .photoUrl("x")
                .build();
        when(tutorProfileRepository.findFeatured(any())).thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(tutor)));

        StudentDashboardResponseDTO res = service.getMyDashboard(student);

        assertEquals("Aluno", res.name());
        assertEquals("EM3", res.grade());
        assertNotNull(res.stats());
        assertEquals(2L, res.stats().lessons());
        assertEquals(1.5, res.stats().hours());
        assertEquals(1, res.stats().achievements().size());
        assertEquals("FIRST_LESSON", res.stats().achievements().get(0).code());
        assertEquals(1, res.recommendedTutors().size());
        assertEquals(List.of(), res.recommendedTutors().get(0).subjects());
    }

    @Test
    @DisplayName("GET subjects: quando não houver profile, deve retornar vazio")
    void shouldGetMySubjectsEmptyWhenNoProfile() {
        UUID studentId = UUID.randomUUID();
        User student = User.builder().id(studentId).build();
        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.empty());

        StudentSubjectsResponseDTO res = service.getMySubjects(student);
        assertEquals(List.of(), res.subjects());
    }

    @Test
    @DisplayName("GET profile: quando não houver profile, deve retornar grade null e subjects vazias")
    void shouldGetMyProfileEmptyWhenNoProfile() {
        UUID studentId = UUID.randomUUID();
        User student = User.builder().id(studentId).build();
        when(studentProfileRepository.findById(studentId)).thenReturn(Optional.empty());

        StudentProfileResponseDTO res = service.getMyProfile(student);
        assertNull(res.grade());
        assertEquals(List.of(), res.subjectsInterest());
    }
}

