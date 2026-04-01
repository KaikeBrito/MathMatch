package com.example.mathmatch.modules.student.service;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.gamification.service.GamificationService;
import com.example.mathmatch.modules.student.dto.StudentProfileResponseDTO;
import com.example.mathmatch.modules.student.dto.UpdateStudentProfileRequestDTO;
import com.example.mathmatch.modules.student.model.StudentProfile;
import com.example.mathmatch.modules.student.repository.StudentProfileRepository;
import com.example.mathmatch.modules.tutor.model.Subject;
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
}

