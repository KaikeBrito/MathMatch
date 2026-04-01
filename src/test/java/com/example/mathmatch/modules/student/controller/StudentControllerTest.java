package com.example.mathmatch.modules.student.controller;

import com.example.mathmatch.modules.auth.model.Role;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import com.example.mathmatch.modules.student.dto.StudentDashboardResponseDTO;
import com.example.mathmatch.modules.student.dto.StudentPaymentsResponseDTO;
import com.example.mathmatch.modules.student.dto.StudentProfileResponseDTO;
import com.example.mathmatch.modules.student.dto.StudentSubjectsResponseDTO;
import com.example.mathmatch.modules.student.dto.UpdateStudentPaymentsRequestDTO;
import com.example.mathmatch.modules.student.dto.UpdateStudentProfileRequestDTO;
import com.example.mathmatch.modules.student.model.StudentProfile;
import com.example.mathmatch.modules.student.service.StudentDashboardService;
import com.example.mathmatch.modules.student.service.StudentPaymentsService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudentControllerTest {

    @Test
    void dashboard_shouldCallGetOrCreate_andReturn200() {
        StudentDashboardService dashboard = mock(StudentDashboardService.class);
        StudentPaymentsService payments = mock(StudentPaymentsService.class);
        StudentController controller = new StudentController(dashboard, payments);

        User student = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("s@test.com").password("x").name("S").active(true).build();

        when(dashboard.getOrCreateProfile(eq(student))).thenReturn(StudentProfile.builder().user(student).build());
        when(dashboard.getMyDashboard(eq(student))).thenReturn(StudentDashboardResponseDTO.builder().name("S").build());

        var entity = controller.getMyDashboard(student);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void subjects_shouldReturn200() {
        StudentDashboardService dashboard = mock(StudentDashboardService.class);
        StudentPaymentsService payments = mock(StudentPaymentsService.class);
        StudentController controller = new StudentController(dashboard, payments);

        User student = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("s@test.com").password("x").name("S").active(true).build();

        when(dashboard.getOrCreateProfile(eq(student))).thenReturn(StudentProfile.builder().user(student).build());
        when(dashboard.getMySubjects(eq(student))).thenReturn(StudentSubjectsResponseDTO.builder().subjects(List.of()).build());

        var entity = controller.getMySubjects(student);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void profile_get_shouldReturn200() {
        StudentDashboardService dashboard = mock(StudentDashboardService.class);
        StudentPaymentsService payments = mock(StudentPaymentsService.class);
        StudentController controller = new StudentController(dashboard, payments);

        User student = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("s@test.com").password("x").name("S").active(true).build();

        when(dashboard.getOrCreateProfile(eq(student))).thenReturn(StudentProfile.builder().user(student).build());
        when(dashboard.getMyProfile(eq(student))).thenReturn(StudentProfileResponseDTO.builder().grade("EM3").build());

        var entity = controller.getMyProfile(student);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void profile_patch_shouldReturn200() {
        StudentDashboardService dashboard = mock(StudentDashboardService.class);
        StudentPaymentsService payments = mock(StudentPaymentsService.class);
        StudentController controller = new StudentController(dashboard, payments);

        User student = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("s@test.com").password("x").name("S").active(true).build();

        when(dashboard.updateMyProfile(eq(student), any(UpdateStudentProfileRequestDTO.class)))
                .thenReturn(StudentProfileResponseDTO.builder().grade("EM3").build());

        var entity = controller.updateMyProfile(student, UpdateStudentProfileRequestDTO.builder().grade("EM3").build());
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void payments_get_shouldReturn200() {
        StudentDashboardService dashboard = mock(StudentDashboardService.class);
        StudentPaymentsService payments = mock(StudentPaymentsService.class);
        StudentController controller = new StudentController(dashboard, payments);

        User student = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("s@test.com").password("x").name("S").active(true).build();

        when(payments.getOrCreateProfile(eq(student))).thenReturn(StudentProfile.builder().user(student).build());
        when(payments.getMyPayments(eq(student), eq(50))).thenReturn(StudentPaymentsResponseDTO.builder().preferredMethod(PaymentMethod.PIX).history(List.of()).build());

        var entity = controller.getMyPayments(student, 50);
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void payments_patch_shouldReturn200() {
        StudentDashboardService dashboard = mock(StudentDashboardService.class);
        StudentPaymentsService payments = mock(StudentPaymentsService.class);
        StudentController controller = new StudentController(dashboard, payments);

        User student = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).email("s@test.com").password("x").name("S").active(true).build();

        when(payments.updatePreferredMethod(eq(student), any(UpdateStudentPaymentsRequestDTO.class)))
                .thenReturn(StudentPaymentsResponseDTO.builder().preferredMethod(PaymentMethod.PIX).history(List.of()).build());

        var entity = controller.updateMyPayments(student, UpdateStudentPaymentsRequestDTO.builder().preferredMethod(PaymentMethod.PIX).build());
        assertThat(entity.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}

