package com.example.mathmatch.modules.tutor.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never; 
import static org.mockito.Mockito.times;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.files.FileStorageService;
import com.example.mathmatch.modules.tutor.dto.AvailabilityRequest;
import com.example.mathmatch.modules.tutor.dto.TutorProfileRequest;
import com.example.mathmatch.modules.tutor.dto.TutorResponse;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.tutor.repository.AvailabilitySlotRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;

@ExtendWith(MockitoExtension.class)
class TutorServiceTest {

    @InjectMocks
    private TutorService tutorService;

    @Mock private TutorProfileRepository tutorProfileRepository;
    @Mock private AvailabilitySlotRepository availabilitySlotRepository;
    @Mock private FileStorageService fileStorageService;

    @Test
    @DisplayName("UpdateProfile: Deve atualizar bio e preço e retornar DTO")
    void shouldUpdateProfileSuccessfully() {
        UUID tutorId = UUID.randomUUID();
        User user = User.builder().name("Tutor Name").build();
        TutorProfile existingProfile = TutorProfile.builder().id(tutorId).user(user).bio("Old Bio").build();
        
        TutorProfileRequest request = new TutorProfileRequest();
        request.setBio("New Bio");
        
        request.setHourlyRateCents(5000); 

        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.of(existingProfile));
        
        when(tutorProfileRepository.save(any(TutorProfile.class))).thenAnswer(i -> i.getArguments()[0]);

        TutorResponse response = tutorService.updateProfile(tutorId, request);

        assertEquals("New Bio", response.getBio());
        
        assertEquals(5000, response.getHourlyRateCents()); 
        
        verify(tutorProfileRepository).save(existingProfile);
    }

    @Test
    @DisplayName("UploadAvatar: Deve armazenar arquivo e atualizar URL")
    void shouldUploadAvatarSuccessfully() {
        UUID tutorId = UUID.randomUUID();
        User user = User.builder().name("Tutor Name").build();
        TutorProfile existingProfile = TutorProfile.builder().id(tutorId).user(user).build();
        
        MockMultipartFile file = new MockMultipartFile("file", "test.jpg", "image/jpeg", "image bytes".getBytes());

        when(tutorProfileRepository.findById(tutorId)).thenReturn(Optional.of(existingProfile));
        when(fileStorageService.storeFile(file)).thenReturn("http://s3.bucket/test.jpg");

        TutorResponse response = tutorService.uploadAvatar(tutorId, file);

        assertEquals("http://s3.bucket/test.jpg", response.getPhotoUrl());
        verify(tutorProfileRepository).save(existingProfile);
    }

    @Test
    @DisplayName("AddAvailability: Deve criar slot se não houver conflito")
    void shouldAddAvailabilityWhenNoConflict() {
        UUID tutorId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.now().plusDays(1).withHour(10);
        LocalDateTime end = start.plusHours(1);
        AvailabilityRequest request = new AvailabilityRequest();
        request.setStart(start);
        request.setEnd(end);

        when(availabilitySlotRepository.existsOverlappingSlot(tutorId, start, end)).thenReturn(false);
        when(tutorProfileRepository.getReferenceById(tutorId)).thenReturn(new TutorProfile());

        tutorService.addAvailability(tutorId, request);

        verify(availabilitySlotRepository, times(1)).save(any(AvailabilitySlot.class));
    }

    @Test
    @DisplayName("AddAvailability: Deve lançar erro se houver conflito de horário")
    void shouldThrowErrorWhenSlotConflicts() {
        UUID tutorId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.now().plusDays(1);
        LocalDateTime end = start.plusHours(1);
        AvailabilityRequest request = new AvailabilityRequest();
        request.setStart(start);
        request.setEnd(end);

        when(availabilitySlotRepository.existsOverlappingSlot(tutorId, start, end)).thenReturn(true);

        assertThrows(ResponseStatusException.class, () -> tutorService.addAvailability(tutorId, request));
        
        verify(availabilitySlotRepository, never()).save(any());
    }
}