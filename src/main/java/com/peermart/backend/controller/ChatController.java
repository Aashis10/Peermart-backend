package com.peermart.backend.controller;

import com.peermart.backend.dto.request.SendMessageRequest;
import com.peermart.backend.dto.request.StartConversationRequest;
import com.peermart.backend.dto.response.ChatMessageResponse;
import com.peermart.backend.dto.response.ConversationResponse;
import com.peermart.backend.dto.response.MessageResponse;
import com.peermart.backend.dto.response.UnreadCountResponse;
import com.peermart.backend.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/conversations")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationResponse startConversation(
            @Valid @RequestBody StartConversationRequest request,
            Authentication authentication
    ) {
        return chatService.startOrGetConversation(request, authentication.getName());
    }

    @GetMapping
    public Page<ConversationResponse> getMyConversations(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return chatService.getMyConversations(authentication.getName(), page, size);
    }

    @GetMapping("/unread-count")
    public UnreadCountResponse getUnreadCount(Authentication authentication) {
        return chatService.getTotalUnreadCount(authentication.getName());
    }

    @GetMapping("/{id}")
    public ConversationResponse getConversation(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return chatService.getConversationById(id, authentication.getName());
    }

    @GetMapping("/{id}/messages")
    public Page<ChatMessageResponse> getMessages(
            @PathVariable Long id,
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return chatService.getMessages(id, authentication.getName(), page, size);
    }

    @PostMapping("/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatMessageResponse sendMessage(
            @PathVariable Long id,
            @Valid @RequestBody SendMessageRequest request,
            Authentication authentication
    ) {
        return chatService.sendMessage(id, request, authentication.getName());
    }

    @PutMapping("/{id}/messages/read")
    public MessageResponse markMessagesAsRead(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return chatService.markMessagesAsRead(id, authentication.getName());
    }
}
