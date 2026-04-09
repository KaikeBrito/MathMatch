package com.example.mathmatch.modules.tutor.service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.files.FileStorageService;
import com.example.mathmatch.modules.tutor.dto.AvailabilityRequest;
import com.example.mathmatch.modules.tutor.dto.AvailabilityResponse;
import com.example.mathmatch.modules.tutor.dto.TutorProfileRequest;
import com.example.mathmatch.modules.tutor.dto.TutorResponse;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.Subject;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.model.VerificationStatus;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.SubjectRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import com.example.mathmatch.shared.dto.PageResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class TutorService {

    private final TutorProfileRepository tutorProfileRepository;
    private final AvailabilitySlotRepository availabilitySlotRepository;
    private final SubjectRepository subjectRepository;
    private final FileStorageService fileStorageService;

    @Transactional
    @CacheEvict(value = "tutors", key = "#userId")
    public TutorResponse updateProfile(UUID userId, TutorProfileRequest request) {
        TutorProfile profile = tutorProfileRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Perfil de tutor não encontrado"));

        if (request.bio() != null) profile.setBio(request.bio());
        if (request.hourlyRateCents() != null) profile.setHourlyRateCents(request.hourlyRateCents());
        if (request.subjects() != null && !request.subjects().isEmpty()) {
            Set<Subject> subjectsFound = subjectRepository.findAllByNameIn(request.subjects());
            
            if (subjectsFound.size() != request.subjects().size()) {
                log.warn("Algumas matérias enviadas não foram encontradas no catálogo.");
            }
            
            profile.setSubjects(subjectsFound);
        } else if (request.subjects() != null && request.subjects().isEmpty()) {
            profile.setSubjects(new HashSet<>());
        }

        TutorProfile savedProfile = tutorProfileRepository.save(profile);
        return mapToResponse(savedProfile);
    }
    
    @Transactional
    @CacheEvict(value = "tutors", key = "#userId")
    public TutorResponse uploadAvatar(UUID userId, MultipartFile file) {
        TutorProfile profile = tutorProfileRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Perfil não encontrado"));

        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O arquivo não pode estar vazio.");
        }
        if (file.getContentType() == null || !file.getContentType().startsWith("image/")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Apenas arquivos de imagem são permitidos.");
        }

        String oldPhotoUrl = profile.getPhotoUrl();

        String photoUrl = fileStorageService.storeFile(file);

        profile.setPhotoUrl(photoUrl);
        tutorProfileRepository.save(profile);

        if (oldPhotoUrl != null && oldPhotoUrl.contains("/files/")) {
            fileStorageService.deleteFile(oldPhotoUrl);
        }

        return mapToResponse(profile);
    }
    
    @Transactional(readOnly = true)
    public TutorProfile findById(UUID id) {
        return tutorProfileRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Perfil de tutor não encontrado"));
    }
    
    @Transactional(readOnly = true)
    @Cacheable(value = "tutors", key = "#userId")
    public TutorResponse getProfile(UUID userId) {
        log.info("Buscando perfil no Banco de Dados para ID: {}", userId); 
        TutorProfile profile = tutorProfileRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tutor não encontrado"));
        return mapToResponse(profile);
    }

    @Transactional(readOnly = true)
    public PageResponse<TutorResponse> searchTutors(String subject, Integer maxPrice, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<TutorResponse> mapped = tutorProfileRepository.searchTutors(subject, maxPrice, pageable)
                .map(this::mapToResponse);
        return PageResponse.of(mapped);
    }

    @Transactional(readOnly = true)
    public List<TutorResponse> getFeaturedTutors(Pageable pageable) {
        return tutorProfileRepository.findFeatured(pageable)
                .map(this::mapToResponse)
                .toList();
    }
    
    @Transactional(readOnly = true)
    @Cacheable(value = "tutor-slots", key = "#userId")
    public List<AvailabilityResponse> getAvailableSlots(UUID userId) {
        return availabilitySlotRepository.findAllByTutorIdAndStartTimeAfterAndIsBookedFalseOrderByStartTime(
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
    @CacheEvict(value = "tutor-slots", key = "#userId")
    public void addAvailability(UUID userId, AvailabilityRequest request) {
        if (request.end().isBefore(request.start().plusMinutes(30))) {
             throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A disponibilidade deve ter no mínimo 30 minutos.");
        }
        if (request.start().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não é possível criar horário no passado");
        }

        boolean conflict = availabilitySlotRepository.existsOverlappingSlot(
                userId, request.start(), request.end());
        
        if (conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Conflito de horário detectado");
        }

        TutorProfile tutor = tutorProfileRepository.getReferenceById(userId);

        AvailabilitySlot slot = AvailabilitySlot.builder()
                .tutor(tutor)
                .startTime(request.start())
                .endTime(request.end())
                .isBooked(false)
                .build();

        availabilitySlotRepository.save(slot);
    }

    @Transactional(readOnly = true)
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
    @CacheEvict(value = "tutor-slots", key = "#userId")
    public void deleteAvailability(UUID userId, UUID slotId) {
        AvailabilitySlot slot = availabilitySlotRepository.findByIdAndTutorUserId(slotId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Horário não encontrado"));

        if (slot.isBooked()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não é possível apagar um horário já agendado. Realize o cancelamento da aula.");
        }

        availabilitySlotRepository.delete(slot);
    }
    
    
    private TutorResponse mapToResponse(TutorProfile profile) {
        return TutorResponse.builder()
                .id(profile.getId())
                .name(profile.getUser().getName())
                .bio(profile.getBio())
                .hourlyRateCents(profile.getHourlyRateCents() != null ? profile.getHourlyRateCents().longValue() : null)
                .subjects(profile.getSubjects() != null ? 
                    profile.getSubjects().stream()
                           .map(Subject::getName)
                           .collect(Collectors.toList()) 
                    : null)                
                .verified(profile.getVerificationStatus() != null
                        && profile.getVerificationStatus() == VerificationStatus.APPROVED)
                .verificationStatus(profile.getVerificationStatus() != null
                        ? profile.getVerificationStatus().name()
                        : VerificationStatus.PENDING_DOCUMENTS.name())
                .photoUrl(profile.getPhotoUrl()) 
                .rating(profile.getAverageRating()) 
                .reviews(profile.getReviewCount())
                .build();
    }
}