package com.example.mathmatch.modules.review.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.review.dto.CreateReviewDTO;
import com.example.mathmatch.modules.review.dto.ReviewResponseDTO;
import com.example.mathmatch.modules.review.model.Review;
import com.example.mathmatch.modules.review.repository.ReviewRepository;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j; // Adicionado log

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;
    private final TutorProfileRepository tutorProfileRepository;

    @Transactional
    @Caching(evict = {
        @CacheEvict(value = "tutors", key = "#result.tutorId"), 
        @CacheEvict(value = "tutor-reviews", key = "#result.tutorId") 
    })
    public ReviewCreationResult createReview(UUID studentId, CreateReviewDTO request) {
        Booking booking = bookingRepository.findById(request.getBookingId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada"));

        validateReviewRules(booking, studentId);

        if (reviewRepository.existsByBookingId(booking.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Você já avaliou esta aula.");
        }

        Review review = Review.builder()
                .booking(booking)
                .rating(request.getRating())
                .comment(request.getComment())
                .build();

        reviewRepository.save(review);
        
        updateTutorReputation(booking.getTutor().getId());

        log.info("⭐ Nova avaliação criada para Tutor {}", booking.getTutor().getId());

        return new ReviewCreationResult(booking.getTutor().getId());
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "tutor-reviews", key = "#tutorId + '-' + #pageable.pageNumber")
    public Page<ReviewResponseDTO> getReviewsByTutor(UUID tutorId, Pageable pageable) {
        log.info("🔎 Buscando reviews no banco para Tutor {}", tutorId);
        return reviewRepository.findAllByBooking_Tutor_UserId(tutorId, pageable)
                .map(this::mapToResponse);
    }

    private void validateReviewRules(Booking booking, UUID studentId) {
        if (!booking.getStudent().getId().equals(studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não pode avaliar uma aula que não é sua.");
        }

        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Apenas aulas confirmadas/pagas podem ser avaliadas.");
        }

        if (booking.getSlot().getEndTime().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Você só pode avaliar a aula após o término dela.");
        }
    }

    private void updateTutorReputation(UUID tutorProfileId) {
        Double average = reviewRepository.calculateAverageRating(tutorProfileId);
        Integer count = reviewRepository.countByBooking_Tutor_Id(tutorProfileId);

        if (average == null) average = 0.0;
        
        average = Math.round(average * 10.0) / 10.0;

        TutorProfile tutor = tutorProfileRepository.getReferenceById(tutorProfileId);
        tutor.setAverageRating(average);
        tutor.setReviewCount(count);
        
        tutorProfileRepository.save(tutor);
    }
    
    private ReviewResponseDTO mapToResponse(Review review) {
        return ReviewResponseDTO.builder()
                .id(review.getId())
                .studentName(review.getBooking().getStudent().getName())
                .rating(review.getRating())
                .comment(review.getComment())
                .createdAt(review.getCreatedAt())
                .build();
    }

    public record ReviewCreationResult(UUID tutorId) {}
}