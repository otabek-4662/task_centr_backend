package com.taskcenter.service;

import com.taskcenter.dto.*;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.ChatMessage;
import com.taskcenter.model.ChatMessageType;
import com.taskcenter.model.User;
import com.taskcenter.repository.ChatMessageRepository;
import com.taskcenter.repository.MessageReadStatusRepository;
import com.taskcenter.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.taskcenter.repository.NotificationRepository;
import com.taskcenter.model.Notification;

@Service
public class ChatService {

    private final ChatMessageRepository chatMessageRepository;
    private final MessageReadStatusRepository readStatusRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ChatPresenceService presenceService;
    private final NotificationRepository notificationRepository;
    private final com.taskcenter.repository.MessageReactionRepository reactionRepository;

    private final ChatFiles files;
    private final ChatRoomNotificationService roomNotifications;
    private final ProfileService profileDirectory;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private ChatSendIdempotency idempotency;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private ChatAbuseLimits abuse;

    public ChatService(ChatFiles files, ChatMessageRepository chatMessageRepository,
                       MessageReadStatusRepository readStatusRepository,
                       UserRepository userRepository,
                       SimpMessagingTemplate messagingTemplate,
                       ChatPresenceService presenceService,
                       NotificationRepository notificationRepository,
                       com.taskcenter.repository.MessageReactionRepository reactionRepository) {
        this(files,chatMessageRepository,readStatusRepository,userRepository,messagingTemplate,presenceService,notificationRepository,reactionRepository,null);
    }

    public ChatService(ChatFiles files, ChatMessageRepository chatMessageRepository,MessageReadStatusRepository readStatusRepository,
        UserRepository userRepository,SimpMessagingTemplate messagingTemplate,ChatPresenceService presenceService,
        NotificationRepository notificationRepository,com.taskcenter.repository.MessageReactionRepository reactionRepository,
        ChatRoomNotificationService roomNotifications) {
        this(files,chatMessageRepository,readStatusRepository,userRepository,messagingTemplate,presenceService,
            notificationRepository,reactionRepository,roomNotifications,null);
    }
    @org.springframework.beans.factory.annotation.Autowired
    public ChatService(ChatFiles files, ChatMessageRepository chatMessageRepository,MessageReadStatusRepository readStatusRepository,
        UserRepository userRepository,SimpMessagingTemplate messagingTemplate,ChatPresenceService presenceService,
        NotificationRepository notificationRepository,com.taskcenter.repository.MessageReactionRepository reactionRepository,
        ChatRoomNotificationService roomNotifications,ProfileService profileDirectory) {
        this.roomNotifications=roomNotifications;
        this.profileDirectory=profileDirectory;
        this.files = files;
        this.chatMessageRepository = chatMessageRepository;
        this.readStatusRepository = readStatusRepository;
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
        this.presenceService = presenceService;
        this.notificationRepository = notificationRepository;
        this.reactionRepository = reactionRepository;
    }

    // ==================== XABAR YUBORISH ====================

    @Transactional
    public ChatMessageDto sendPublicMessage(String senderId, SendPublicMessageRequest req) {
        if(abuse!=null) abuse.check(senderId,ChatAbuseLimits.Kind.SEND);
        User sender = getUser(senderId);

        if ((req.getContent() == null || req.getContent().trim().isEmpty()) 
            && (req.getAttachments() == null || req.getAttachments().isEmpty())) {
            throw new BadRequestException("Xabar matni yoki fayl biriktirilgan bo'lishi shart");
        }

        String fingerprint=ChatSendIdempotency.validateAndFingerprint(ChatMessageType.PUBLIC,"global",req.getContent(),req.getReplyToId(),req.getAttachments(),req.getClientMessageId());
        var previous=idempotency==null?null:idempotency.previous(senderId,req.getClientMessageId(),fingerprint);
        if(previous!=null) return toDto(previous);
        ChatMessage message = ChatMessage.builder()
                .clientMessageId(req.getClientMessageId()).clientPayloadHash(fingerprint)
                .senderId(sender.getId())
                .sender(sender)
                .content(req.getContent() != null ? req.getContent().trim() : "")
                .type(ChatMessageType.PUBLIC)
                .replyToId(req.getReplyToId()==null||req.getReplyToId().isBlank()?null:req.getReplyToId())
                .build();

        if (req.getAttachments() != null && !req.getAttachments().isEmpty()) {
            message.setAttachments(files.claim(senderId, message, req.getAttachments()));
        }

        if (req.getReplyToId() != null && !req.getReplyToId().isBlank()) {
            ChatMessage replyTo = getMessage(req.getReplyToId());
            if (!sameConversation(message, replyTo)) {
                throw new BadRequestException("Javob shu suhbatdagi xabarga tegishli bo‘lishi kerak");
            }
            message.setReplyTo(replyTo);
        }

        ChatMessage saved = chatMessageRepository.save(message);
        ChatMessageDto dto = toDto(saved);

        publish("/topic/public-chat", dto);
        if (roomNotifications!=null) roomNotifications.notifyMessage(ChatMessageType.PUBLIC,ChatRoomStateService.GLOBAL,senderId,saved.getContent());

        return dto;
    }

    @Transactional
    public ChatMessageDto sendDirectMessage(String senderId, SendDirectMessageRequest req) {
        if (senderId.equals(req.getRecipientId())) {
            throw new BadRequestException("O'zingizga shaxsiy xabar yubora olmaysiz");
        }

        if(abuse!=null) abuse.check(senderId,ChatAbuseLimits.Kind.SEND);
        var locked=ChatBlockService.lockUsers(userRepository,senderId,req.getRecipientId());
        User sender=locked.get(senderId),recipient=locked.get(req.getRecipientId());
        if(sender==null||recipient==null)throw new ResourceNotFoundException("Foydalanuvchi topilmadi");
        if (!sender.canAuthenticate()||!recipient.canAuthenticate() || userRepository.chatBlocked(senderId,recipient.getId())) throw new ForbiddenException("Ushbu foydalanuvchiga xabar yuborib bo‘lmaydi");

        if ((req.getContent() == null || req.getContent().trim().isEmpty()) 
            && (req.getAttachments() == null || req.getAttachments().isEmpty())) {
            throw new BadRequestException("Xabar matni yoki fayl biriktirilgan bo'lishi shart");
        }

        String fingerprint=ChatSendIdempotency.validateAndFingerprint(ChatMessageType.DIRECT,recipient.getId(),req.getContent(),req.getReplyToId(),req.getAttachments(),req.getClientMessageId());
        var previous=idempotency==null?null:idempotency.previous(senderId,req.getClientMessageId(),fingerprint);
        if(previous!=null) {
            if(chatMessageRepository.isHidden(senderId,previous.getId())) throw new com.taskcenter.exception.ConflictException("MESSAGE_RETRY_GONE","Xabar mavjud emas");
            return toDto(previous);
        }
        ChatMessage message = ChatMessage.builder()
                .clientMessageId(req.getClientMessageId()).clientPayloadHash(fingerprint)
                .senderId(sender.getId())
                .sender(sender)
                .recipientId(recipient.getId())
                .recipient(recipient)
                .content(req.getContent() != null ? req.getContent().trim() : "")
                .type(ChatMessageType.DIRECT)
                .replyToId(req.getReplyToId()==null||req.getReplyToId().isBlank()?null:req.getReplyToId())
                .build();

        if (req.getAttachments() != null && !req.getAttachments().isEmpty()) {
            message.setAttachments(files.claim(senderId, message, req.getAttachments()));
        }

        if (req.getReplyToId() != null && !req.getReplyToId().isBlank()) {
            ChatMessage replyTo = getMessage(req.getReplyToId());
            if (!sameConversation(message, replyTo) || chatMessageRepository.isHidden(senderId,replyTo.getId())) {
                throw new BadRequestException("Javob shu suhbatdagi xabarga tegishli bo‘lishi kerak");
            }
            message.setReplyTo(replyTo);
        }

        ChatMessage saved = chatMessageRepository.save(message);
        ChatMessageDto dto = toDto(saved);

        publishToUser(recipient.getId(), "/queue/private-chat", dto);
        publishToUser(sender.getId(), "/queue/private-chat", dto);

        var mode=userRepository.directNotificationMode(recipient.getId(),senderId).orElse(com.taskcenter.model.ChatRoomState.NotificationMode.ALL);
        boolean wantsNotice=mode==com.taskcenter.model.ChatRoomState.NotificationMode.ALL ||
            (mode==com.taskcenter.model.ChatRoomState.NotificationMode.MENTIONS && ChatRoomNotificationService.mentions(saved.getContent()).contains(recipient.getName().toLowerCase(java.util.Locale.ROOT)));
        if (wantsNotice && !presenceService.isOnline(recipient.getUsername())) {
            Notification notification = Notification.builder()
                    .userId(recipient.getId())
                    .title("Yangi xabar")
                    .message(sender.getFullName() + " sizga xabar yubordi")
                    .type("NEW_DM")
                    .referenceId(saved.getId())
                    .build();
            notificationRepository.save(notification);
            
            NotificationDto notifDto = NotificationDto.builder()
                    .id(notification.getId())
                    .title(notification.getTitle())
                    .message(notification.getMessage())
                    .read(notification.isRead())
                    .type(notification.getType())
                    .referenceId(notification.getReferenceId())
                    .createdAt(notification.getCreatedAt())
                    .build();
            publishToUser(recipient.getId(), "/queue/notifications", notifDto);
        }

        return dto;
    }

    // ==================== XABARNI TAHRIRLASH ====================

    @Transactional
    public ChatMessageDto editMessage(String messageId, String currentUserId, EditMessageRequest req) {
        ChatMessage message = getMessage(messageId);

        if (!message.getSenderId().equals(currentUserId)) {
            throw new ForbiddenException("Faqat o'z xabaringizni tahrirlashingiz mumkin");
        }

        if (req == null || req.getContent() == null || req.getContent().isBlank() || req.getContent().length() > 2000) {
            throw new BadRequestException("Xabar matni 1–2000 belgidan iborat bo‘lishi kerak");
        }
        if (message.getCreatedAt()!=null && com.taskcenter.util.AppTime.nowUtc().isAfter(message.getCreatedAt().plusHours(48)))
            throw new ForbiddenException("Xabarni 48 soatdan keyin tahrirlab bo‘lmaydi");
        message.setContent(req.getContent().trim());
        message.setEditedAt(com.taskcenter.util.AppTime.nowUtc());

        ChatMessage saved = chatMessageRepository.save(message);
        ChatMessage loaded = chatMessageRepository.findWithDetailsById(saved.getId())
                .orElse(saved);
        ChatMessageDto dto = toDto(loaded);

        ChatEvent<ChatMessageDto> event = ChatEvent.of("MESSAGE_EDITED", dto);

        if (message.getType() == ChatMessageType.PUBLIC) {
            publish("/topic/public-chat-events", event);
        } else {
            publishToUser(
                    message.getSenderId(), "/queue/chat-events", event);
            if (message.getRecipientId() != null) {
                publishToUser(
                        message.getRecipientId(), "/queue/chat-events", event);
            }
        }

        return dto;
    }

    // ==================== XABARNI O'CHIRISH ====================

    @Transactional
    public void deleteMessage(String messageId, String currentUserId) {
        ChatMessage message = getMessage(messageId);

        if (!message.getSenderId().equals(currentUserId)) {
            throw new ForbiddenException("Faqat o'z xabaringizni o'chirishingiz mumkin");
        }

        chatMessageRepository.delete(message);

        Map<String, String> deletePayload = Map.of("messageId", messageId);
        ChatEvent<Map<String, String>> event = ChatEvent.of("MESSAGE_DELETED", deletePayload);

        if (message.getType() == ChatMessageType.PUBLIC) {
            publish("/topic/public-chat-events", event);
        } else {
            publishToUser(
                    message.getSenderId(), "/queue/chat-events", event);
            if (message.getRecipientId() != null) {
                publishToUser(
                        message.getRecipientId(), "/queue/chat-events", event);
            }
        }
    }

    // ==================== XABARLARNI O'QISH ====================

    @Transactional(readOnly = true)
    public Page<ChatMessageDto> getPublicMessages(Pageable pageable) {
        Page<ChatMessage> page = chatMessageRepository.findByTypeOrderByCreatedAtDesc(ChatMessageType.PUBLIC, pageable);
        return mapPageWithBatchReadCounts(page, pageable);
    }

    @Transactional(readOnly = true)
    public Page<ChatMessageDto> getDirectMessages(String currentUserId, String otherUserId, Pageable pageable) {
        // History remains scoped to this participant pair after an account is removed.
        Page<ChatMessage> page = chatMessageRepository.findDirectMessages(currentUserId, otherUserId, ChatMessageType.DIRECT, pageable);
        return redactHiddenReplies(mapPageWithBatchReadCounts(page, pageable),currentUserId);
    }

    Page<ChatMessageDto> mapPageWithBatchReadCounts(Page<ChatMessage> page, Pageable pageable) {
        List<ChatMessage> content = page.getContent();
        if (content.size() <= 1) {
            return page.map(this::toDto);
        }
        loadCollections(content);
        Map<String, Long> readCounts = fetchBatchReadCounts(content);
        var people = historyUsers(content);
        List<ChatMessageDto> dtos = content.stream()
                .map(msg -> toDtoWithReadCount(msg, readCounts.getOrDefault(msg.getId(), 0L), people))
                .collect(Collectors.toList());
        return new PageImpl<>(dtos, pageable, page.getTotalElements());
    }

    private Page<ChatMessageDto> redactHiddenReplies(Page<ChatMessageDto> page,String actor) {
        redactHiddenReplies(page.getContent(),actor);return page;
    }
    private void redactHiddenReplies(java.util.Collection<ChatMessageDto> dtos,String actor) {
        Set<String> replies=dtos.stream().map(ChatMessageDto::getReplyTo).filter(Objects::nonNull)
                .map(ChatMessageDto.ReplyInfo::getId).collect(Collectors.toSet());
        if(replies.isEmpty()) return;
        var hidden=chatMessageRepository.hiddenIds(actor,replies);
        if(hidden!=null&&!hidden.isEmpty()) dtos.forEach(dto->{if(dto.getReplyTo()!=null&&hidden.contains(dto.getReplyTo().getId()))dto.setReplyTo(null);});
    }

    private void loadCollections(Collection<ChatMessage> messages) {
        List<String> ids = messages.stream().map(ChatMessage::getId).filter(Objects::nonNull).distinct().toList();
        for (int offset=0;offset<ids.size();offset+=500) {
            var batch=ids.subList(offset,Math.min(offset+500,ids.size()));
            chatMessageRepository.fetchAttachmentsForMessages(batch);
            chatMessageRepository.fetchReactionsForMessages(batch);
        }
    }

    private Map<String, Long> fetchBatchReadCounts(Collection<ChatMessage> messages) {
        Set<String> ids = messages.stream()
                .map(ChatMessage::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            List<Object[]> rows = readStatusRepository.countByMessageIds(ids);
            if (rows == null || rows.isEmpty()) {
                return Collections.emptyMap();
            }
            Map<String, Long> map = new HashMap<>();
            for (Object[] row : rows) {
                if (row != null && row.length >= 2 && row[0] != null && row[1] instanceof Number num) {
                    map.put(row[0].toString(), num.longValue());
                }
            }
            return map;
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    // ==================== O'QILGANLIK BELGISI (READ RECEIPTS) ====================

    @Transactional
    public void markAsRead(String messageId, String userId) {
        ChatMessage message = getMessage(messageId);

        if (message.getSenderId().equals(userId)) {
            return;
        }

        if (message.getType() == ChatMessageType.DIRECT
                && !Objects.equals(message.getRecipientId(), userId)) {
            throw new ForbiddenException("Bu shaxsiy xabarni o'qilgan deb belgilashga ruxsat yo'q");
        }

        if (readStatusRepository.insertIfAbsent(UUID.randomUUID().toString(),messageId,userId)>0) {

            User sender = userRepository.findById(message.getSenderId()).orElse(null);
            if (sender == null) return;
            Map<String, String> readPayload = Map.of(
                    "messageId", messageId,
                    "readBy", userId
            );
            publishToUser(
                    sender.getId(), "/queue/chat-events",
                    ChatEvent.of("MESSAGE_READ", readPayload));
        }
    }

    @Transactional
    public int markAllAsRead(String currentUserId, String otherUserId) {
        int count = readStatusRepository.markAllAsRead(currentUserId, otherUserId);

        if (count > 0) {
            User otherUser = userRepository.findById(otherUserId).orElse(null);
            if (otherUser == null) return count;
            Map<String, String> readPayload = Map.of(
                    "readBy", currentUserId,
                    "conversationWith", otherUserId
            );
            publishToUser(
                    otherUser.getId(), "/queue/chat-events",
                    ChatEvent.of("ALL_MESSAGES_READ", readPayload));
        }

        return count;
    }

    // ==================== SUHBATLAR RO'YXATI (SQL DISTINCT ON + BATCH LOADING) ====================

    @Transactional(readOnly = true)
    public List<ConversationDto> getConversations(String currentUserId) {
        // The first query selects one ID per peer. An entity-graph second query
        // resolves lazy to-one replies in batches; replay the ID order explicitly.
        List<String> latestIds = chatMessageRepository.findLatestDirectMessageIdsPerConversation(currentUserId);
        Map<String, ChatMessage> byId = new HashMap<>();
        for (int offset = 0; offset < latestIds.size(); offset += 500) {
            List<String> batch = latestIds.subList(offset, Math.min(offset + 500, latestIds.size()));
            chatMessageRepository.findConversationMessagesByIds(currentUserId, batch)
                    .forEach(message -> byId.put(message.getId(), message));
        }
        Map<String, ChatMessage> latestPerPartner = new LinkedHashMap<>();
        for (String id : latestIds) {
            ChatMessage msg = byId.get(id);
            if (msg == null) continue; // Deleted between reads; never reveal stale data.
            String partnerId = msg.getSenderId().equals(currentUserId) ? msg.getRecipientId() : msg.getSenderId();
            if (partnerId != null) latestPerPartner.putIfAbsent(partnerId, msg);
        }

        if (latestPerPartner.isEmpty()) {
            return Collections.emptyList();
        }

        loadCollections(latestPerPartner.values());
        var partnerUserMap = historyUsers(latestPerPartner.values());

        // Grouped lookup is supported on both production and test databases.
        // Do not retry every peer individually if a database read fails.
        Map<String, Long> unreadByPartner = new HashMap<>();
        for (Object[] row : chatMessageRepository.countUnreadDirectMessagesGroupedBySender(currentUserId)) {
            if (row != null && row.length >= 2 && row[0] != null && row[1] instanceof Number num) {
                unreadByPartner.put(row[0].toString(), num.longValue());
            }
        }

        Map<String, Long> readCounts = fetchBatchReadCounts(latestPerPartner.values());
        Set<String> onlineUsernames = profileDirectory==null?safeGetOnlineUsers():Set.of();
        Map<String,ProfileService.LegacyPresence> visiblePresence=profileDirectory==null?Map.of():
                profileDirectory.legacyPresence(currentUserId,latestPerPartner.keySet());

        var result=latestPerPartner.values().stream().map(msg -> {
            String otherUserId = msg.getSenderId().equals(currentUserId)
                    ? msg.getRecipientId()
                    : msg.getSenderId();
            User otherUser = partnerUserMap.get(otherUserId);
            boolean deleted = otherUser == null;

            long unread = unreadByPartner.getOrDefault(otherUserId, 0L);

            ChatMessageDto lastMsgDto = toDtoWithReadCount(msg, readCounts.getOrDefault(msg.getId(), 0L), partnerUserMap);
            boolean isOnline = !deleted && onlineUsernames.contains(otherUser.getName());
            ChatUserDto peer=deleted ? ChatUserDto.builder().id(otherUserId).name(User.DELETED_NAME)
                            .fullName(User.DELETED_NAME).build() : toUserDto(otherUser, isOnline);
            if(profileDirectory!=null){
                var allowed=visiblePresence.get(otherUserId);
                peer.setOnline(allowed!=null&&allowed.online());
                peer.setLastSeenAt(allowed==null?null:allowed.lastSeenAt());
            }

            return ConversationDto.builder().user(peer)
                    .lastMessage(lastMsgDto)
                    .unreadCount(unread)
                    .lastMessageAt(msg.getCreatedAt())
                    .build();
        }).collect(Collectors.toList());
        redactHiddenReplies(result.stream().map(ConversationDto::getLastMessage).toList(),currentUserId);
        return result;
    }

    // ==================== FOYDALANUVCHILAR RO'YXATI ====================

    @Transactional(readOnly = true)
    public List<ChatUserDto> getChatUsers(String currentUserId) {
        if(profileDirectory!=null)return profileDirectory.legacyDirectory(currentUserId);
        List<ChatUserDto> users = userRepository.findChatUsers(currentUserId);
        if (users.isEmpty()) return users;
        Set<String> online = users.size() > 1 ? safeGetOnlineUsers() : null;
        for (ChatUserDto user : users) {
            user.setOnline(online != null ? online.contains(user.getName()) : presenceService.isOnline(user.getName()));
            user.setEmail(null);
        }
        return users;
    }

    @Transactional(readOnly=true)
    public Page<ChatUserDto> searchChatUsers(String actor,String query,Pageable page) {
        if(profileDirectory!=null)return profileDirectory.legacyDirectorySearch(actor,query,page);
        if(query==null||query.length()>80) throw new BadRequestException("Qidiruv matni yaroqsiz");
        String term=query.strip().toLowerCase(Locale.ROOT);if(term.startsWith("@")) term=term.substring(1);
        String pattern="%"+term.replace("!","!!").replace("%","!%").replace("_","!_")+"%";
        return userRepository.searchChatPeople(actor,pattern,org.springframework.data.domain.PageRequest.of(page.getPageNumber(),Math.min(page.getPageSize(),100)))
            .map(u->{u.setEmail(null);return u;});
    }

    @Transactional(readOnly=true)
    public Set<String> getVisibleOnlineUsers(String actor){
        return profileDirectory==null?Set.of():profileDirectory.legacyOnline(actor);
    }

    private Set<String> safeGetOnlineUsers() {
        try {
            return presenceService.getOnlineUsers();
        } catch (Exception e) {
            return Collections.emptySet();
        }
    }

    // ==================== QIDIRUV ====================
    
    @Transactional(readOnly = true)
    public Page<ChatMessageDto> searchAllMessages(String currentUserId, String query, Pageable pageable) {
        Page<ChatMessage> page = chatMessageRepository.searchAllMessages(currentUserId, query, pageable);
        return redactHiddenReplies(mapPageWithBatchReadCounts(page, pageable),currentUserId);
    }

    @Transactional(readOnly = true)
    public Page<ChatMessageDto> searchPublicMessages(String query, Pageable pageable) {
        Page<ChatMessage> page = chatMessageRepository.searchPublicMessages(query, ChatMessageType.PUBLIC, pageable);
        return mapPageWithBatchReadCounts(page, pageable);
    }

    @Transactional(readOnly = true)
    public Page<ChatMessageDto> searchDirectMessages(String currentUserId, String otherUserId,
                                                      String query, Pageable pageable) {
        // History remains scoped to this participant pair after an account is removed.
        Page<ChatMessage> page = chatMessageRepository.searchDirectMessages(
                currentUserId, otherUserId, query, ChatMessageType.DIRECT, pageable);
        return redactHiddenReplies(mapPageWithBatchReadCounts(page, pageable),currentUserId);
    }

    // ==================== TYPING INDICATOR ====================

    public void sendTypingEvent(String senderUsername, String recipientId, boolean isPublic) {
        Map<String, String> payload = Map.of(
                "username", senderUsername,
                "typing", "true"
        );
        ChatEvent<Map<String, String>> event = ChatEvent.of("TYPING", payload);

        if (isPublic) {
            publish("/topic/typing", event);
        } else if (recipientId != null) {
            User recipient = getUser(recipientId);
            var sender=userRepository.findByName(senderUsername);
            if(sender.isEmpty()||userRepository.chatBlocked(sender.get().getId(),recipient.getId())) return;
            publishToUser(
                    recipient.getId(), "/queue/typing", event);
        }
    }

    // ==================== REACTION ====================

    @Transactional
    public ChatMessageDto toggleReaction(String messageId, String userId, String emoji) {
        ChatMessage visible = getMessage(messageId);
        if (visible.getType() == ChatMessageType.DIRECT &&
                !Objects.equals(visible.getSenderId(),userId) && !Objects.equals(visible.getRecipientId(),userId)) {
            throw new ForbiddenException("Bu shaxsiy xabarga reaksiya bildirishga ruxsat yo‘q");
        }
        if (emoji == null || emoji.isBlank() || emoji.length() > 50) {
            throw new BadRequestException("Reaksiya yaroqsiz");
        }
        // Serialize toggles on the same message so concurrent reactions cannot
        // violate the unique message/user constraint.
        ChatMessage message = chatMessageRepository.lockForReaction(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("Xabar topilmadi"));
        User user = getUser(userId);

        Optional<com.taskcenter.model.MessageReaction> existing = reactionRepository
                .findByMessageIdAndUserId(messageId, userId);

        if (existing.isPresent()) {
            com.taskcenter.model.MessageReaction reaction = existing.get();
            if (reaction.getEmoji().equals(emoji)) {
                reactionRepository.delete(reaction);
            } else {
                reaction.setEmoji(emoji);
                reactionRepository.save(reaction);
            }
        } else {
            com.taskcenter.model.MessageReaction reaction = com.taskcenter.model.MessageReaction.builder()
                    .messageId(messageId)
                    .message(message)
                    .userId(userId)
                    .user(user)
                    .emoji(emoji)
                    .build();
            reactionRepository.save(reaction);
        }

        ChatMessage updated = chatMessageRepository.findWithDetailsById(messageId).orElse(message);
        ChatMessageDto dto = toDto(updated);

        ChatEvent<ChatMessageDto> event = ChatEvent.of("MESSAGE_REACTION", dto);
        if (updated.getType() == ChatMessageType.PUBLIC) {
            publish("/topic/public-chat-events", event);
        } else {
            publishToUser(
                    updated.getSenderId(), "/queue/chat-events", event);
            if (updated.getRecipientId() != null) {
                publishToUser(
                        updated.getRecipientId(), "/queue/chat-events", event);
            }
        }

        return dto;
    }

    // ==================== ONLINE STATUS ====================

    @Transactional
    public void updateLastSeen(String userId) {
        userRepository.findById(userId).ifPresent(user -> {
            user.setLastSeenAt(LocalDateTime.now());
            userRepository.save(user);
        });
    }

    public void broadcastOnlineStatus(String username, boolean online) {
        Map<String, Object> payload = Map.of(
                "username", username,
                "online", online
        );
        publish("/topic/presence",
                ChatEvent.of("PRESENCE", payload));
    }

    // ==================== YORDAMCHI METODLAR ====================

    private User getUser(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Foydalanuvchi topilmadi: " + userId));
    }

    private ChatMessage getMessage(String messageId) {
        ChatMessage message = chatMessageRepository.findById(messageId)
                .orElseThrow(() -> new ResourceNotFoundException("Xabar topilmadi: " + messageId));
        if (message.getType()!=ChatMessageType.PUBLIC && message.getType()!=ChatMessageType.DIRECT)
            throw new ForbiddenException("Bu xabar uchun xona API sini ishlating");
        return message;
    }

    private ChatUserDto toUserDto(User user, boolean online) {
        return ChatUserDto.builder()
                .id(user.getId())
                .name(user.getName())
                .fullName(user.getFullName())
                .online(online)
                .lastSeenAt(user.getLastSeenAt())
                .build();
    }

    ChatMessageDto toDto(ChatMessage message) {
        long readCount = 0;
        try {
            readCount = readStatusRepository.countByMessageId(message.getId());
        } catch (Exception ignored) {
        }
        return toDtoWithReadCount(message, readCount, historyUsers(List.of(message)));
    }

    // Native conversation queries, replies and reactions may contain a lazy proxy to a
    // hidden user. Resolve all such IDs in one filtered query without dereferencing it.
    private Map<String, User> historyUsers(Collection<ChatMessage> messages) {
        Map<String, User> people = new HashMap<>();
        Set<String> ids = new HashSet<>();
        java.util.function.BiConsumer<String,User> collect = (id, user) -> {
            if (id == null) return;
            if (user != null && org.hibernate.Hibernate.isInitialized(user)) people.put(id,user);
            else ids.add(id);
        };
        for (ChatMessage message : messages) {
            collect.accept(message.getSenderId(), message.getSender());
            collect.accept(message.getRecipientId(), message.getRecipient());
            ChatMessage reply = message.getReplyTo();
            if (sameConversation(message, reply)) collect.accept(reply.getSenderId(), reply.getSender());
            if (message.getReactions() != null) {
                message.getReactions().forEach(r -> collect.accept(r.getUserId(), r.getUser()));
            }
        }
        ids.removeAll(people.keySet());
        if (!ids.isEmpty()) userRepository.findByIdIn(ids).forEach(user -> people.put(user.getId(), user));
        return people;
    }

    private static String historyName(Map<String, User> people, String id) {
        if (id == null) return null;
        User user = people.get(id);
        return user == null ? User.DELETED_NAME : user.getName();
    }

    private ChatMessageDto toDtoWithReadCount(ChatMessage message, long readCount, Map<String, User> people) {
        User sender = people.get(message.getSenderId());
        ChatMessageDto.ChatMessageDtoBuilder builder = ChatMessageDto.builder()
                .id(message.getId())
                .senderId(message.getSenderId())
                .senderName(historyName(people, message.getSenderId()))
                .senderFullName(sender != null ? sender.getFullName() : User.DELETED_NAME)
                .recipientId(message.getRecipientId())
                .recipientName(historyName(people, message.getRecipientId()))
                .content(message.getContent())
                .type(message.getType())
                .createdAt(message.getCreatedAt())
                .edited(message.getEditedAt() != null)
                .editedAt(message.getEditedAt())
                .readCount((int) readCount);

        if (message.getAttachments() != null) {
            builder.attachments(message.getAttachments().stream().map(a -> 
                MessageAttachmentDto.builder()
                    .id(a.getId())
                    .fileUrl(a.getFileUrl())
                    .fileType(a.getFileType())
                    .fileSize(a.getFileSize())
                    .thumbnailUrl(a.getThumbnailUrl())
                    .build()
            ).collect(Collectors.toList()));
        }

        if (message.getReactions() != null) {
            builder.reactions(message.getReactions().stream().map(r ->
                MessageReactionDto.builder()
                    .id(r.getId())
                    .userId(r.getUserId())
                    .userName(historyName(people, r.getUserId()))
                    .emoji(r.getEmoji())
                    .createdAt(r.getCreatedAt())
                    .build()
            ).collect(Collectors.toList()));
        }

        if (sameConversation(message, message.getReplyTo())) {
            ChatMessage reply = message.getReplyTo();
            String replyContent = reply.getContent();
            if (replyContent != null && replyContent.length() > 100) {
                replyContent = replyContent.substring(0, 100) + "...";
            }
            builder.replyTo(ChatMessageDto.ReplyInfo.builder()
                    .id(reply.getId())
                    .content(replyContent)
                    .senderName(historyName(people, reply.getSenderId()))
                    .build());
        }

        return builder.build();
    }

    private void publish(String destination, Object payload) {
        AfterCommit.publish(() -> messagingTemplate.convertAndSend(destination, payload));
    }

    private void publishToUser(String userId, String destination, Object payload) {
        AfterCommit.publish(() -> messagingTemplate.convertAndSendToUser(userId, destination, payload));
    }

    static boolean sameConversation(ChatMessage message, ChatMessage reply) {
        if (reply == null || reply.getDeletedAt() != null || message.getType() != reply.getType()) return false;
        if (message.getType() == ChatMessageType.PUBLIC) return reply.getRecipientId() == null;
        if (message.getType()==ChatMessageType.GROUP || message.getType()==ChatMessageType.WORKSPACE)
            return message.getRoomId()!=null && message.getRoomId().equals(reply.getRoomId());
        String from = message.getSenderId();
        String to = message.getRecipientId();
        return message.getType() == ChatMessageType.DIRECT && from != null && to != null
                && ((from.equals(reply.getSenderId()) && to.equals(reply.getRecipientId()))
                 || (from.equals(reply.getRecipientId()) && to.equals(reply.getSenderId())));
    }
}
