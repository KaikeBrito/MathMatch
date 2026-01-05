package com.example.mathmatch.modules.tutor.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.tutor.dto.AvailabilityRequest;
import com.example.mathmatch.modules.tutor.dto.AvailabilityResponse;
import com.example.mathmatch.modules.tutor.dto.TutorProfileRequest;
import com.example.mathmatch.modules.tutor.dto.TutorResponse;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TutorService {

    private final TutorProfileRepository tutorProfileRepository;
    private final AvailabilitySlotRepository availabilitySlotRepository;

    @Transactional
    public TutorResponse updateProfile(UUID userId, TutorProfileRequest request) {
        TutorProfile profile = tutorProfileRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Perfil de tutor não encontrado"));

        if (request.getBio() != null) profile.setBio(request.getBio());
        if (request.getHourlyRateCents() != null) profile.setHourlyRateCents(request.getHourlyRateCents());
        if (request.getSubjects() != null) profile.setSubjects(request.getSubjects());
        
        TutorProfile savedProfile = tutorProfileRepository.save(profile);
        return mapToResponse(savedProfile);
    }
    
    @Transactional
    public TutorResponse getProfile(UUID userId) {
        TutorProfile profile = tutorProfileRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tutor não encontrado"));
        return mapToResponse(profile);
    }

    @Transactional(readOnly = true)
    public Page<TutorResponse> searchTutors(String subject, Integer maxPrice, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        
        return tutorProfileRepository.searchTutors(subject, maxPrice, pageable)
                .map(this::mapToResponse);
    }
    
    @Transactional
    public void addAvailability(UUID userId, AvailabilityRequest request) {
        if (request.getEnd().isBefore(request.getStart())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Data final deve ser após inicial");
        }
        if (request.getStart().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não é possível criar horário no passado");
        }

        boolean conflict = availabilitySlotRepository.existsOverlappingSlot(
                userId, request.getStart(), request.getEnd());
        
        if (conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Conflito de horário detectado");
        }

        TutorProfile tutor = tutorProfileRepository.getReferenceById(userId);

        AvailabilitySlot slot = AvailabilitySlot.builder()
                .tutor(tutor)
                .startTime(request.getStart())
                .endTime(request.getEnd())
                .isBooked(false)
                .build();

        availabilitySlotRepository.save(slot);
    }

    @Transactional
    public List<AvailabilityResponse> getMyFutureSlots(UUID userId) {
        return availabilitySlotRepository.findAllByTutorUserIdAndStartTimeAfterOrderByStartTime(
                    userId, LocalDateTime.now()
                ).stream()
                .map(slot -> AvailabilityResponse.builder()
                        .id(slot.getId())
                        .start(slot.getStartTime())
                        .end(slot.getEndTime())
                        .isBooked(slot.isBooked())
                        .build())
                .collect(Collectors.toList());
    }

    @Transactional
    public void deleteAvailability(UUID userId, UUID slotId) {
        AvailabilitySlot slot = availabilitySlotRepository.findByIdAndTutorUserId(slotId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Horário não encontrado"));

        if (slot.isBooked()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não é possível apagar um horário já agendado. Realize o cancelamento da aula.");
        }

        availabilitySlotRepository.delete(slot);
    }
    
    @Transactional
    private TutorResponse mapToResponse(TutorProfile profile) {
        return TutorResponse.builder()
                .id(profile.getUserId())
                .name(profile.getUser().getName())
                .bio(profile.getBio())
                .hourlyRateCents(profile.getHourlyRateCents())
                .subjects(profile.getSubjects())
                .verified(profile.isVerified())
                // .photoUrl(profile.getPhotoUrl())
                .build();
    }
}