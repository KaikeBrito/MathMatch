package com.example.mathmatch.modules.communication.controller;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.utils.AuthHelper;
import com.example.mathmatch.modules.communication.dto.ChatMessageDTO;
import com.example.mathmatch.modules.communication.model.ChatMessage;
import com.example.mathmatch.modules.communication.service.ChatService;
import com.example.mathmatch.shared.dto.PageResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Messages", description = "Chat REST entre aluno e tutor")
public class ChatController {

    private final SimpMessagingTemplate messagingTemplate;
    private final ChatService chatService;
    private final AuthHelper authHelper;
    
    private static final String QUEUE_MESSAGES_DESTINATION = "/queue/messages";
    
    /**
     * Endpoint REST para envio de mensagem (Fallback e Documentação).
     * URL: POST /api/v1/messages
     */
    @PostMapping("/api/v1/messages")
    public ResponseEntity<ChatMessage> sendMessage(
            @RequestBody @Valid ChatMessageDTO chatMessageDTO,
            Authentication authentication
    ) {
    	User currentUser = authHelper.extractUser(authentication);
    	
        ChatMessage savedMsg = chatService.saveMessage(currentUser.getId(), chatMessageDTO);

        messagingTemplate.convertAndSendToUser(
                savedMsg.getRecipient().toString(), 
                QUEUE_MESSAGES_DESTINATION,            
                savedMsg                               
        );
        
        messagingTemplate.convertAndSendToUser(
                savedMsg.getSender().toString(), 
                QUEUE_MESSAGES_DESTINATION,            
                savedMsg                               
        );

        return ResponseEntity.ok(savedMsg);
    }

    /**
     * Endpoint STOMP para receber mensagens via WebSocket.
     * O Frontend envia para: /app/chat
     * * Segurança: Usamos 'Principal' para garantir que o sender é quem diz ser.
     */
    @MessageMapping("/chat")
    public void processMessage(@Payload @Valid ChatMessageDTO chatMessageDTO, Principal principal) {
        UUID senderId = UUID.fromString(principal.getName());

        log.debug("📨 [WS] Recebendo mensagem de: {}", senderId);

        ChatMessage savedMsg = chatService.saveMessage(senderId, chatMessageDTO);

        messagingTemplate.convertAndSendToUser(
                savedMsg.getRecipient().toString(), 
                QUEUE_MESSAGES_DESTINATION,            
                savedMsg                               
        );
        
        messagingTemplate.convertAndSendToUser(
                savedMsg.getSender().toString(), 
                QUEUE_MESSAGES_DESTINATION,          
                savedMsg                               
        );
    }

    /**
     * Carrega o histórico ao abrir a conversa (REST).
     * URL: GET /api/v1/messages/{recipientId}?page=0&size=20
     */
    @GetMapping("/api/v1/messages/{recipientId}")
    public ResponseEntity<PageResponse<ChatMessage>> getChatHistory(
            @PathVariable UUID recipientId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication
    ) {
        User currentUser = (User) authentication.getPrincipal();

        Pageable pageable = PageRequest.of(page, size, Sort.by("sentAt").descending());

        return ResponseEntity.ok(PageResponse.of(
                chatService.getChatHistory(currentUser.getId(), recipientId, pageable)));
    }

    /**
     * Marca mensagens como lidas.
     * URL: PUT /api/v1/messages/{senderId}/read
     */
    @PutMapping("/api/v1/messages/{senderId}/read")
    public ResponseEntity<Void> markAsRead(
            @PathVariable UUID senderId,
            Authentication authentication
    ) {
        User currentUser = (User) authentication.getPrincipal();
        
        chatService.markMessagesAsRead(currentUser.getId(), senderId);
        
        return ResponseEntity.noContent().build();
    }
}