package com.example.mathmatch.modules.tutor.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.files.FileStorageService;
import com.example.mathmatch.modules.tutor.dto.AvailabilityRequest;
import com.example.mathmatch.modules.tutor.dto.AvailabilityResponse;
import com.example.mathmatch.modules.tutor.dto.TutorProfileRequest;
import com.example.mathmatch.modules.tutor.dto.TutorResponse;
import com.example.mathmatch.shared.dto.PageResponse;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.Subject;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.SubjectRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

@ExtendWith(MockitoExtension.class)
class TutorServiceTest {

    @InjectMocks
    private TutorService tutorService;

    @Mock private TutorProfileRepository tutorProfileRepository;
    @Mock private AvailabilitySlotRepository availabilitySlotRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private FileStorageService fileStorageService;

    @Test
    @DisplayName("Deve atualizar perfil do tutor com sucesso")
    void shouldUpdateProfileSuccessfully() {
        UUID tutorId = UUID.randomUUID();
        TutorProfileRequest request = TutorProfileRequest.builder()
                .bio("Bio Nova")
                .hourlyRateCents(5000)
                .subjects(List.of("Physics"))
                .build();
        
        User user = new User();
        user.setName("Tutor Name");

        TutorProfile existingProfile = new TutorProfile();
        existingProfile.setId(tutorId);
        existingProfile.setUser(user);
        existingProfile.setBio("Velha Bio");
        
        Subject physicsSubject = new Subject(tutorId, "Physics"); 
        
        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.of(existingProfile));
        when(subjectRepository.findAllByNameIn(anyList())).thenReturn(Set.of(physicsSubject)); 
        
        when(tutorProfileRepository.save(any(TutorProfile.class))).thenAnswer(i -> {
            TutorProfile p = i.getArgument(0);
            p.setSubjects(Set.of(physicsSubject)); 
            return p;
        });

        TutorResponse response = tutorService.updateProfile(tutorId, request);

        assertEquals("Bio Nova", response.bio());
        assertEquals(5000, response.hourlyRateCents());
        
        assertEquals(1, response.subjects().size());
        assertEquals("Physics", response.subjects().get(0));
        
        verify(tutorProfileRepository).save(existingProfile);
    }

    @Test
    @DisplayName("Deve fazer upload de avatar com sucesso")
    void shouldUploadAvatarSuccessfully() {
        UUID tutorId = UUID.randomUUID();
        MultipartFile file = mock(MultipartFile.class);
        
        User user = new User();
        user.setName("Tutor");
        
        TutorProfile profile = new TutorProfile();
        profile.setId(tutorId);
        profile.setUser(user);

        when(file.isEmpty()).thenReturn(false);
        when(file.getContentType()).thenReturn("image/png");
        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.of(profile));
        when(fileStorageService.storeFile(file)).thenReturn("http://s3.bucket/photo.png");
        when(tutorProfileRepository.save(any(TutorProfile.class))).thenReturn(profile);

        TutorResponse response = tutorService.uploadAvatar(tutorId, file);

        assertEquals("http://s3.bucket/photo.png", response.photoUrl());
        verify(tutorProfileRepository).save(profile);
    }

    @Test
    @DisplayName("Deve buscar tutores paginados (Search)")
    void shouldSearchTutors() {
        String subject = "Math";
        Integer maxPrice = 10000;
        Pageable pageable = PageRequest.of(0, 10);

        User user = new User();
        user.setName("Tutor Math");
        TutorProfile profile = new TutorProfile();
        profile.setUser(user);
        
        Page<TutorProfile> page = new PageImpl<>(List.of(profile));

        when(tutorProfileRepository.searchTutors(subject, maxPrice, pageable)).thenReturn(page);

        PageResponse<TutorResponse> result = tutorService.searchTutors(subject, maxPrice, 0, 10);

        assertEquals(1, result.totalElements());
        assertEquals("Tutor Math", result.content().get(0).name());
    }

    @Test
    @DisplayName("Deve adicionar disponibilidade com sucesso")
    void shouldAddAvailability() {
        UUID tutorId = UUID.randomUUID();
        AvailabilityRequest request = new AvailabilityRequest(
        	    LocalDateTime.now().plusDays(1).withHour(10).withMinute(0), // start
        	    LocalDateTime.now().plusDays(1).withHour(11).withMinute(0)  // end
        	);

        when(availabilitySlotRepository.existsOverlappingSlot(eq(tutorId), any(), any())).thenReturn(false);
        when(tutorProfileRepository.getReferenceById(tutorId)).thenReturn(new TutorProfile());

        tutorService.addAvailability(tutorId, request);

        verify(availabilitySlotRepository).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("Erro: Conflito de horário ao adicionar disponibilidade")
    void shouldThrowConflictWhenSlotOverlaps() {
        UUID tutorId = UUID.randomUUID();
        AvailabilityRequest request = new AvailabilityRequest(
        	    LocalDateTime.now().plusDays(1).withHour(10).withMinute(0), // start
        	    LocalDateTime.now().plusDays(1).withHour(11).withMinute(0)  // end
        	);;

        when(availabilitySlotRepository.existsOverlappingSlot(eq(tutorId), any(), any())).thenReturn(true);

        assertThrows(ResponseStatusException.class, () -> tutorService.addAvailability(tutorId, request));
    }

    @Test
    @DisplayName("Deve retornar featured tutores")
    void shouldGetFeaturedTutors() {
        User user = new User();
        user.setName("Featured");
        TutorProfile profile = new TutorProfile();
        profile.setUser(user);

        when(tutorProfileRepository.findFeatured(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(profile)));

        List<TutorResponse> res = tutorService.getFeaturedTutors(PageRequest.of(0, 6));
        assertEquals(1, res.size());
        assertEquals("Featured", res.get(0).name());
    }

    @Test
    @DisplayName("Deve retornar slots disponíveis (mapeamento DTO)")
    void shouldGetAvailableSlots() {
        UUID tutorId = UUID.randomUUID();
        AvailabilitySlot slot = AvailabilitySlot.builder()
                .id(UUID.randomUUID())
                .startTime(LocalDateTime.now().plusDays(1))
                .endTime(LocalDateTime.now().plusDays(1).plusHours(1))
                .isBooked(false)
                .build();

        when(availabilitySlotRepository.findAllByTutorIdAndStartTimeAfterAndIsBookedFalseOrderByStartTime(eq(tutorId), any()))
                .thenReturn(List.of(slot));

        List<AvailabilityResponse> res = tutorService.getAvailableSlots(tutorId);
        assertEquals(1, res.size());
        assertEquals(slot.getId(), res.get(0).id());
    }

    @Test
    @DisplayName("Erro: deleteAvailability deve falhar se slot estiver booked")
    void shouldThrowWhenDeletingBookedSlot() {
        UUID tutorId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        AvailabilitySlot slot = AvailabilitySlot.builder()
                .id(slotId)
                .isBooked(true)
                .build();

        when(availabilitySlotRepository.findByIdAndTutorUserId(slotId, tutorId))
                .thenReturn(Optional.of(slot));

        assertThrows(ResponseStatusException.class, () -> tutorService.deleteAvailability(tutorId, slotId));
    }
}