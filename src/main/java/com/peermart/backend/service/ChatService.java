package com.peermart.backend.service;

import com.peermart.backend.dto.request.SendMessageRequest;
import com.peermart.backend.dto.request.StartConversationRequest;
import com.peermart.backend.dto.response.ChatMessageResponse;
import com.peermart.backend.dto.response.ConversationResponse;
import com.peermart.backend.dto.response.MessageResponse;
import com.peermart.backend.dto.response.UnreadCountResponse;
import com.peermart.backend.entity.Conversation;
import com.peermart.backend.entity.Message;
import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.enums.NotificationType;
import com.peermart.backend.exception.ResourceNotFoundException;
import com.peermart.backend.repository.ConversationRepository;
import com.peermart.backend.repository.MessageRepository;
import com.peermart.backend.repository.NotificationRepository;
import com.peermart.backend.repository.ProductRepository;
import com.peermart.backend.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class ChatService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;

    public ChatService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            UserRepository userRepository,
            ProductRepository productRepository,
            NotificationService notificationService,
            NotificationRepository notificationRepository
    ) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.notificationService = notificationService;
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public ConversationResponse startOrGetConversation(
            StartConversationRequest request,
            String currentUserEmail
    ) {
        User currentUser = findUserByEmail(currentUserEmail);

        if (currentUser.getId().equals(request.recipientId())) {
            throw new IllegalArgumentException("You cannot start a conversation with yourself");
        }

        User recipient = userRepository.findById(request.recipientId())
                .orElseThrow(() -> new ResourceNotFoundException("Recipient user not found"));

        Product relatedProduct = null;
        if (request.productId() != null) {
            relatedProduct = productRepository.findById(request.productId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
            if (relatedProduct.isRemovedByAdmin()) {
                throw new ResourceNotFoundException("Product not found");
            }
        }

        User p1 = currentUser.getId() < recipient.getId() ? currentUser : recipient;
        User p2 = currentUser.getId() < recipient.getId() ? recipient : currentUser;

        Optional<Conversation> existing = relatedProduct != null
                ? conversationRepository.findByParticipantOne_IdAndParticipantTwo_IdAndRelatedProduct_Id(
                p1.getId(), p2.getId(), relatedProduct.getId())
                : conversationRepository.findByParticipantOne_IdAndParticipantTwo_IdAndRelatedProductIsNull(
                p1.getId(), p2.getId());

        Conversation conversation = existing.orElseGet(() -> {
            Conversation created = new Conversation();
            created.setParticipantOne(p1);
            created.setParticipantTwo(p2);
            return conversationRepository.save(created);
        });

        if (conversation.getRelatedProduct() == null && relatedProduct != null) {
            conversation.setRelatedProduct(relatedProduct);
            conversation = conversationRepository.save(conversation);
        }

        if (request.initialMessage() != null && !request.initialMessage().isBlank()) {
            persistAndNotifyMessage(conversation, currentUser, request.initialMessage().trim());
        }

        return mapToConversationResponse(conversation, currentUser);
    }

    @Transactional(readOnly = true)
    public Page<ConversationResponse> getMyConversations(
            String currentUserEmail,
            int page,
            int size
    ) {
        validatePagination(page, size);
        User currentUser = findUserByEmail(currentUserEmail);
        Pageable pageable = PageRequest.of(page, size);

        return conversationRepository
                .findByParticipantOrderByUpdatedAtDesc(currentUser.getId(), pageable)
                .map(conv -> mapToConversationResponse(conv, currentUser));
    }

    @Transactional(readOnly = true)
    public ConversationResponse getConversationById(
            Long conversationId,
            String currentUserEmail
    ) {
        User currentUser = findUserByEmail(currentUserEmail);
        Conversation conversation = findAndVerifyParticipant(conversationId, currentUser.getId());
        return mapToConversationResponse(conversation, currentUser);
    }

    @Transactional(readOnly = true)
    public Page<ChatMessageResponse> getMessages(
            Long conversationId,
            String currentUserEmail,
            int page,
            int size
    ) {
        validatePagination(page, size);
        User currentUser = findUserByEmail(currentUserEmail);
        Conversation conversation = findAndVerifyParticipant(conversationId, currentUser.getId());

        Pageable pageable = PageRequest.of(page, size);
        return messageRepository
                .findByConversation_IdOrderByCreatedAtAsc(conversation.getId(), pageable)
                .map(this::mapToMessageResponse);
    }

    @Transactional
    public ChatMessageResponse sendMessage(
            Long conversationId,
            SendMessageRequest request,
            String currentUserEmail
    ) {
        User sender = findUserByEmail(currentUserEmail);
        Conversation conversation = findAndVerifyParticipant(conversationId, sender.getId());

        Message saved = persistAndNotifyMessage(conversation, sender, request.content().trim());
        return mapToMessageResponse(saved);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getTotalUnreadCount(String currentUserEmail) {
        User currentUser = findUserByEmail(currentUserEmail);
        long count = messageRepository.countTotalUnreadMessagesForUser(currentUser.getId());
        return new UnreadCountResponse(count);
    }

    @Transactional
    public MessageResponse markMessagesAsRead(
            Long conversationId,
            String currentUserEmail
    ) {
        User currentUser = findUserByEmail(currentUserEmail);
        Conversation conversation = findAndVerifyParticipant(conversationId, currentUser.getId());
        List<Long> unreadMessageIds = messageRepository.findUnreadMessageIds(
                conversation.getId(),
                currentUser.getId()
        );
        int updated = messageRepository.markMessagesAsRead(conversation.getId(), currentUser.getId());
        if (!unreadMessageIds.isEmpty()) {
            notificationRepository.markRelatedNotificationsAsRead(
                    currentUser.getId(),
                    NotificationType.NEW_CHAT_MESSAGE,
                    "MESSAGE",
                    unreadMessageIds
            );
        }
        return new MessageResponse("Marked " + updated + " messages as read");
    }

    private Message persistAndNotifyMessage(Conversation conversation, User sender, String content) {
        Message message = new Message();
        message.setConversation(conversation);
        message.setSender(sender);
        message.setContent(content);
        message.setRead(false);

        Message savedMessage = messageRepository.save(message);

        conversation.setUpdatedAt(LocalDateTime.now());
        conversationRepository.save(conversation);

        User recipient = conversation.getParticipantOne().getId().equals(sender.getId())
                ? conversation.getParticipantTwo()
                : conversation.getParticipantOne();

        String preview = content.length() > 100 ? content.substring(0, 100) + "..." : content;
        notificationService.createNotification(
                recipient,
                "New Message from " + sender.getFullName(),
                preview,
                NotificationType.NEW_CHAT_MESSAGE,
                savedMessage.getId(),
                "MESSAGE"
        );

        return savedMessage;
    }

    private Conversation findAndVerifyParticipant(Long conversationId, Long userId) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));

        boolean isParticipant = conversation.getParticipantOne().getId().equals(userId)
                || conversation.getParticipantTwo().getId().equals(userId);

        if (!isParticipant) {
            throw new AccessDeniedException("You are not a participant in this conversation");
        }

        return conversation;
    }

    private User findUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private void validatePagination(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page cannot be negative");
        }
        if (size < 1 || size > 50) {
            throw new IllegalArgumentException("Page size must be between 1 and 50");
        }
    }

    private ConversationResponse mapToConversationResponse(Conversation conversation, User currentUser) {
        User other = conversation.getParticipantOne().getId().equals(currentUser.getId())
                ? conversation.getParticipantTwo()
                : conversation.getParticipantOne();

        Product product = conversation.getRelatedProduct();
        Optional<Message> lastMsg = messageRepository
                .findTopByConversation_IdOrderByCreatedAtDesc(conversation.getId());

        long unreadCount = messageRepository
                .countByConversation_IdAndSender_IdNotAndIsReadFalse(conversation.getId(), currentUser.getId());

        return new ConversationResponse(
                conversation.getId(),
                other.getId(),
                other.getFullName(),
                product != null ? product.getId() : null,
                product != null ? product.getTitle() : null,
                lastMsg.map(Message::getContent).orElse(null),
                lastMsg.map(Message::getCreatedAt).orElse(null),
                unreadCount,
                conversation.getCreatedAt(),
                conversation.getUpdatedAt()
        );
    }

    private ChatMessageResponse mapToMessageResponse(Message message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getConversation().getId(),
                message.getSender().getId(),
                message.getSender().getFullName(),
                message.getContent(),
                message.isRead(),
                message.getCreatedAt()
        );
    }
}