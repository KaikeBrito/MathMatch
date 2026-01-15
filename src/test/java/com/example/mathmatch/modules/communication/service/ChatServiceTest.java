package com.example.mathmatch.modules.communication.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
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
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.communication.dto.ChatMessageDTO;
import com.example.mathmatch.modules.communication.model.ChatMessage;
import com.example.mathmatch.modules.communication.repository.ChatRepository;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @InjectMocks
    private ChatService chatService;

    @Mock
    private ChatRepository chatRepository;

    @Mock
    private BookingRepository bookingRepository;

    @Mock // Mock do UserRepository é necessário agora
    private UserRepository userRepository;
    
    @Test
    @DisplayName("Deve salvar mensagem com sucesso quando houver booking ativo")
    void shouldSaveMessageSuccessfully() {
    	UUID currentUserId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        ChatMessageDTO dto = new ChatMessageDTO(currentUserId, recipientId, "Olá, tutor!");

        User currentUser = User.builder().id(currentUserId).build();
        User recipientUser = User.builder().id(recipientId).build();

        when(userRepository.getReferenceById(currentUserId)).thenReturn(currentUser);
        when(userRepository.getReferenceById(recipientId)).thenReturn(recipientUser);

        when(bookingRepository.hasActiveInteraction(currentUserId, recipientId)).thenReturn(true);
        
        when(chatRepository.save(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage msg = invocation.getArgument(0);
            msg.setId(UUID.randomUUID());
            msg.setSentAt(LocalDateTime.now());
            return msg;
        });

        ChatMessage result = chatService.saveMessage(currentUserId, dto);

        assertNotNull(result);
        assertNotNull(result.getId());
        assertEquals("Olá, tutor!", result.getContent());
        assertEquals(currentUser, result.getSender()); 
        assertEquals(currentUserId, result.getSender().getId());
        
        verify(chatRepository).save(any(ChatMessage.class));
    }

    @Test
    @DisplayName("Deve lançar erro ao tentar enviar mensagem para si mesmo")
    void shouldThrowErrorWhenSenderIsRecipient() {
        UUID userId = UUID.randomUUID();
        ChatMessageDTO dto = new ChatMessageDTO(userId, userId, "Msg pra mim mesmo");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, 
            () -> chatService.saveMessage(userId, dto));
        
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(chatRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar erro (Forbidden) se não houver booking entre as partes")
    void shouldThrowForbiddenWhenNoBookingExists() {
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        ChatMessageDTO dto = new ChatMessageDTO(senderId, recipientId, "Olá!");

        when(bookingRepository.hasActiveInteraction(senderId, recipientId)).thenReturn(false);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, 
            () -> chatService.saveMessage(senderId, dto));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(chatRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve buscar histórico de mensagens paginado")
    void shouldGetChatHistory() {
        UUID user1 = UUID.randomUUID();
        UUID user2 = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);
        
        ChatMessage msg = ChatMessage.builder().content("Teste").build();
        Page<ChatMessage> page = new PageImpl<>(List.of(msg));

        when(chatRepository.findChatHistory(user1, user2, pageable)).thenReturn(page);

        Page<ChatMessage> result = chatService.getChatHistory(user1, user2, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        verify(chatRepository).findChatHistory(user1, user2, pageable);
    }

    @Test
    @DisplayName("Deve marcar mensagens como lidas")
    void shouldMarkMessagesAsRead() {
        UUID readerId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();

        chatService.markMessagesAsRead(readerId, senderId);

        verify(chatRepository).markAsRead(readerId, senderId);
    }
}