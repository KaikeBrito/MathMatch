package com.example.mathmatch.modules.booking.service;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.dto.VideoRoomCredentialsDTO;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class MeetingOrchestratorService {

    private final BookingRepository bookingRepository;
    private final LiveKitTokenService liveKitTokenService;

    @Transactional(readOnly = true)
    public VideoRoomCredentialsDTO joinMeeting(UUID bookingId, User requestingUser) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada."));

        validateMeetingAccessRules(booking, requestingUser);

        String roomName = "mathmatch-room-" + booking.getId().toString();
        
        boolean isTutor = booking.getTutor().getUser().getId().equals(requestingUser.getId());
        
        String liveKitToken = liveKitTokenService.generateRoomToken(
                roomName,
                requestingUser.getId().toString(),
                requestingUser.getName(),
                isTutor
        );

        log.info("🚪 Usuário {} recebendo permissão de acesso à sala {}", requestingUser.getEmail(), roomName);

        return VideoRoomCredentialsDTO.builder()
                .wsUrl(liveKitTokenService.getLiveKitUrl())
                .roomName(roomName)
                .token(liveKitToken)
                .build();
    }

    private void validateMeetingAccessRules(Booking booking, User user) {
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A aula não está confirmada ou aguarda pagamento.");
        }

        boolean isStudent = booking.getStudent().getId().equals(user.getId());
        boolean isTutor = booking.getTutor().getUser().getId().equals(user.getId());
        if (!isStudent && !isTutor) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não tem permissão para entrar nesta sala.");
        }

        LocalDateTime fifteenMinsBefore = booking.getSlot().getStartTime().minusMinutes(15);
        if (LocalDateTime.now().isBefore(fifteenMinsBefore)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A sala só será liberada 15 minutos antes do início da aula.");
        }
        
        LocalDateTime twoHoursAfterEnd = booking.getSlot().getEndTime().plusHours(2);
        if (LocalDateTime.now().isAfter(twoHoursAfterEnd)) {
            throw new ResponseStatusException(HttpStatus.GONE, "O período desta aula já foi encerrado.");
        }
    }
}