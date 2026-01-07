package com.example.mathmatch.modules.reviews.service;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.review.dto.CreateReviewDTO;
import com.example.mathmatch.modules.review.model.Review;
import com.example.mathmatch.modules.review.repository.ReviewRepository;
import com.example.mathmatch.modules.review.service.ReviewService;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock
    private ReviewRepository reviewRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private TutorProfileRepository tutorProfileRepository;
    @InjectMocks
    private ReviewService reviewService;

    @Test
    @DisplayName("Deve criar avaliação e atualizar a média do professor corretamente")
    void shouldCreateReviewAndUpdateAverage() {
        UUID studentId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        
        TutorProfile tutor = new TutorProfile();
        tutor.setAverageRating(4.0);
        tutor.setReviewCount(1);
        tutor.setUser(new User());

        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setEndTime(LocalDateTime.now().minusDays(1)); 

        User student = User.builder().id(studentId).build();

        Booking booking = Booking.builder()
                .id(bookingId)
                .student(student)
                .tutor(tutor)
                .slot(slot)
                .status(BookingStatus.CONFIRMED)
                .build();

        CreateReviewDTO dto = new CreateReviewDTO();
        dto.setBookingId(bookingId);
        dto.setRating(5); 
        dto.setComment("Excelente!");

        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(reviewRepository.existsByBookingId(bookingId)).thenReturn(false); // Não avaliou ainda

        reviewService.createReview(studentId, dto);
        
        verify(reviewRepository, times(1)).save(any(Review.class));

        ArgumentCaptor<TutorProfile> tutorCaptor = ArgumentCaptor.forClass(TutorProfile.class);
        verify(tutorProfileRepository).save(tutorCaptor.capture());

        TutorProfile savedTutor = tutorCaptor.getValue();
        
        assertEquals(4.5, savedTutor.getAverageRating());
        assertEquals(2, savedTutor.getReviewCount());
    }

    @Test
    @DisplayName("Erro: Não pode avaliar aula de outro aluno")
    void shouldFailIfStudentIsNotOwner() {
        UUID maliciousStudentId = UUID.randomUUID();
        UUID realOwnerId = UUID.randomUUID();

        Booking booking = Booking.builder()
                .student(User.builder().id(realOwnerId).build())
                .build();

        CreateReviewDTO dto = new CreateReviewDTO();
        dto.setBookingId(UUID.randomUUID());

        when(bookingRepository.findById(any())).thenReturn(Optional.of(booking));

        assertThrows(ResponseStatusException.class, () -> {
            reviewService.createReview(maliciousStudentId, dto);
        });
    }

    @Test
    @DisplayName("Erro: Não pode avaliar aula não confirmada (Pending)")
    void shouldFailIfBookingNotConfirmed() {
        UUID studentId = UUID.randomUUID();
        Booking booking = Booking.builder()
                .student(User.builder().id(studentId).build())
                .status(BookingStatus.PENDING_PAYMENT)
                .build();

        CreateReviewDTO dto = new CreateReviewDTO();
        dto.setBookingId(UUID.randomUUID());

        when(bookingRepository.findById(any())).thenReturn(Optional.of(booking));

        assertThrows(ResponseStatusException.class, () -> {
            reviewService.createReview(studentId, dto);
        });
    }

    @Test
    @DisplayName("Erro: Não pode avaliar aula no futuro")
    void shouldFailIfClassIsInFuture() {
        UUID studentId = UUID.randomUUID();
        
        AvailabilitySlot futureSlot = new AvailabilitySlot();
        futureSlot.setEndTime(LocalDateTime.now().plusHours(1)); // Futuro

        Booking booking = Booking.builder()
                .student(User.builder().id(studentId).build())
                .status(BookingStatus.CONFIRMED)
                .slot(futureSlot)
                .build();

        CreateReviewDTO dto = new CreateReviewDTO();
        dto.setBookingId(UUID.randomUUID());

        when(bookingRepository.findById(any())).thenReturn(Optional.of(booking));

        assertThrows(ResponseStatusException.class, () -> {
            reviewService.createReview(studentId, dto);
        });
    }

    @Test
    @DisplayName("Erro: Não pode avaliar a mesma aula duas vezes")
    void shouldFailIfAlreadyReviewed() {
        UUID studentId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        AvailabilitySlot pastSlot = new AvailabilitySlot();
        pastSlot.setEndTime(LocalDateTime.now().minusHours(1));

        Booking booking = Booking.builder()
                .id(bookingId)
                .student(User.builder().id(studentId).build())
                .status(BookingStatus.CONFIRMED)
                .slot(pastSlot)
                .build();

        CreateReviewDTO dto = new CreateReviewDTO();
        dto.setBookingId(bookingId);

        when(bookingRepository.findById(any())).thenReturn(Optional.of(booking));
        
        when(reviewRepository.existsByBookingId(bookingId)).thenReturn(true); 

        assertThrows(ResponseStatusException.class, () -> {
            reviewService.createReview(studentId, dto);
        });
    }
}