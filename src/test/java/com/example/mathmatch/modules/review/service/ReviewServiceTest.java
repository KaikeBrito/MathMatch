package com.example.mathmatch.modules.review.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.review.dto.CreateReviewDTO;
import com.example.mathmatch.modules.review.model.Review;
import com.example.mathmatch.modules.review.repository.ReviewRepository;
import com.example.mathmatch.modules.review.service.ReviewService.ReviewCreationResult;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @InjectMocks
    private ReviewService reviewService;

    @Mock private ReviewRepository reviewRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private TutorProfileRepository tutorProfileRepository;

    @Test
    @DisplayName("Deve criar avaliação com sucesso e atualizar reputação do tutor")
    void shouldCreateReviewSuccessfully() {
        // Arrange
        UUID studentId = UUID.randomUUID();
        CreateReviewDTO dto = new CreateReviewDTO(UUID.randomUUID(), 5, "Ótima aula!");

        User student = new User();
        student.setId(studentId);
        
        User tutorUser = new User();
        tutorUser.setId(UUID.randomUUID());
        
        TutorProfile tutorProfile = new TutorProfile();
        tutorProfile.setId(UUID.randomUUID());
        tutorProfile.setUser(tutorUser);

        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setEndTime(LocalDateTime.now().minusHours(1)); // Aula no passado

        Booking booking = Booking.builder()
                .id(dto.getBookingId())
                .student(student)
                .tutor(tutorProfile)
                .status(BookingStatus.CONFIRMED)
                .slot(slot)
                .build();

        // Mocks
        when(bookingRepository.findById(dto.getBookingId())).thenReturn(Optional.of(booking));
        when(reviewRepository.existsByBookingId(booking.getId())).thenReturn(false);
        
        // Mock da atualização de reputação
        when(reviewRepository.calculateAverageRating(tutorProfile.getId())).thenReturn(4.5);
        when(reviewRepository.countByBooking_Tutor_Id(tutorProfile.getId())).thenReturn(10);
        when(tutorProfileRepository.getReferenceById(tutorProfile.getId())).thenReturn(tutorProfile);

        // Act
        ReviewCreationResult result = reviewService.createReview(studentId, dto);

        // Assert
        assertNotNull(result);
        assertEquals(tutorProfile.getId(), result.tutorId());
        
        verify(reviewRepository).save(any(Review.class));
        verify(tutorProfileRepository).save(tutorProfile);
        
        assertEquals(4.5, tutorProfile.getAverageRating());
        assertEquals(10, tutorProfile.getReviewCount());
    }

    @Test
    @DisplayName("Erro: Não pode avaliar aula que não pertence ao aluno (Forbidden)")
    void shouldThrowForbiddenIfStudentNotOwner() {
        UUID studentId = UUID.randomUUID();
        UUID otherStudentId = UUID.randomUUID();
        CreateReviewDTO dto = new CreateReviewDTO(UUID.randomUUID(), 5, "Bom");

        User otherStudent = new User();
        otherStudent.setId(otherStudentId);

        Booking booking = Booking.builder()
                .student(otherStudent) // Dono diferente
                .build();

        when(bookingRepository.findById(dto.getBookingId())).thenReturn(Optional.of(booking));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, 
            () -> reviewService.createReview(studentId, dto));
        
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(reviewRepository, never()).save(any());
    }

    @Test
    @DisplayName("Erro: Não pode avaliar aula antes do término (Bad Request)")
    void shouldThrowBadRequestIfClassNotFinished() {
        UUID studentId = UUID.randomUUID();
        CreateReviewDTO dto = new CreateReviewDTO(UUID.randomUUID(), 5, "Bom");

        User student = new User();
        student.setId(studentId);
        
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setEndTime(LocalDateTime.now().plusHours(1)); // Futuro

        Booking booking = Booking.builder()
                .student(student)
                .status(BookingStatus.CONFIRMED)
                .slot(slot)
                .build();

        when(bookingRepository.findById(dto.getBookingId())).thenReturn(Optional.of(booking));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, 
            () -> reviewService.createReview(studentId, dto));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    @DisplayName("Erro: Conflito ao tentar avaliar a mesma aula duas vezes")
    void shouldThrowConflictIfReviewExists() {
        UUID studentId = UUID.randomUUID();
        CreateReviewDTO dto = new CreateReviewDTO(UUID.randomUUID(), 5, "Bom");
        User student = new User();
        student.setId(studentId);
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setEndTime(LocalDateTime.now().minusHours(1));

        Booking booking = Booking.builder()
                .id(dto.getBookingId())
                .student(student)
                .status(BookingStatus.CONFIRMED)
                .slot(slot)
                .build();

        when(bookingRepository.findById(dto.getBookingId())).thenReturn(Optional.of(booking));
        when(reviewRepository.existsByBookingId(booking.getId())).thenReturn(true); // Já existe

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, 
            () -> reviewService.createReview(studentId, dto));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(reviewRepository, never()).save(any());
    }
}