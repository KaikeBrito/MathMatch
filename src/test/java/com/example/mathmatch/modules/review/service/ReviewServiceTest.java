package com.example.mathmatch.modules.review.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.review.dto.CreateReviewDTO;
import com.example.mathmatch.modules.review.dto.ReviewResponseDTO;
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
        UUID tutorId = UUID.randomUUID();
        CreateReviewDTO dto = new CreateReviewDTO(UUID.randomUUID(), 5, "Ótima aula!");

        // Mock dos objetos
        User student = new User();
        student.setId(studentId);
        
        User tutorUser = new User();
        tutorUser.setId(tutorId); // ID do User do Tutor
        
        TutorProfile tutorProfile = new TutorProfile();
        tutorProfile.setId(UUID.randomUUID()); // ID do Profile
        tutorProfile.setUser(tutorUser);

        // Slot no passado (aula já acabou)
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setEndTime(LocalDateTime.now().minusHours(1));

        Booking booking = Booking.builder()
                .id(dto.getBookingId())
                .student(student)
                .tutor(tutorProfile)
                .status(BookingStatus.CONFIRMED)
                .slot(slot)
                .build();

        // Mocks de comportamento
        when(bookingRepository.findById(dto.getBookingId())).thenReturn(Optional.of(booking));
        when(reviewRepository.existsByBookingId(booking.getId())).thenReturn(false);
        // Mock do cálculo de média
        when(reviewRepository.calculateAverageRating(tutorProfile.getId())).thenReturn(4.5);
        when(reviewRepository.countByBooking_Tutor_Id(tutorProfile.getId())).thenReturn(10);
        when(tutorProfileRepository.getReferenceById(tutorProfile.getId())).thenReturn(tutorProfile);

        // Act
        ReviewCreationResult result = reviewService.createReview(studentId, dto);

        // Assert
        assertNotNull(result);
        assertEquals(tutorProfile.getId(), result.tutorId());
        
        // Verifica se salvou a review
        verify(reviewRepository).save(any(Review.class));
        
        // Verifica se atualizou o tutor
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
    }

    @Test
    @DisplayName("Erro: Não pode avaliar aula pendente ou cancelada")
    void shouldThrowBadRequestIfBookingNotConfirmed() {
        UUID studentId = UUID.randomUUID();
        CreateReviewDTO dto = new CreateReviewDTO(UUID.randomUUID(), 5, "Bom");

        User student = new User();
        student.setId(studentId);

        Booking booking = Booking.builder()
                .student(student)
                .status(BookingStatus.PENDING_PAYMENT) // Status inválido
                .build();

        when(bookingRepository.findById(dto.getBookingId())).thenReturn(Optional.of(booking));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, 
            () -> reviewService.createReview(studentId, dto));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    @DisplayName("Erro: Não pode avaliar aula antes do término")
    void shouldThrowBadRequestIfClassNotFinished() {
        UUID studentId = UUID.randomUUID();
        CreateReviewDTO dto = new CreateReviewDTO(UUID.randomUUID(), 5, "Bom");

        User student = new User();
        student.setId(studentId);
        
        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setEndTime(LocalDateTime.now().plusHours(1)); // Termina no futuro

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
    @DisplayName("Erro: Não pode avaliar a mesma aula duas vezes (Conflict)")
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
    
    @Test
    @DisplayName("Deve listar reviews paginados por tutor")
    void shouldGetReviewsByTutor() {
        UUID tutorId = UUID.randomUUID();
        Pageable pageable = Pageable.unpaged();
        
        User student = new User();
        student.setName("Student Name");
        
        Booking booking = Booking.builder().student(student).build();
        
        Review review = Review.builder()
                .id(UUID.randomUUID())
                .booking(booking)
                .rating(5)
                .comment("Top")
                .createdAt(LocalDateTime.now())
                .build();
        
        Page<Review> page = new PageImpl<>(List.of(review));
        
        when(reviewRepository.findAllByBooking_Tutor_UserId(tutorId, pageable)).thenReturn(page);
        
        Page<ReviewResponseDTO> result = reviewService.getReviewsByTutor(tutorId, pageable);
        
        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        assertEquals("Student Name", result.getContent().get(0).getStudentName());
    }
}