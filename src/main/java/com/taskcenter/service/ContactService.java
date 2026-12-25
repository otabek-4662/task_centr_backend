package com.taskcenter.service;

import com.taskcenter.dto.AddContactRequest;
import com.taskcenter.dto.ChatUserDto;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ConflictException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.User;
import com.taskcenter.model.UserContact;
import com.taskcenter.repository.UserContactRepository;
import com.taskcenter.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class ContactService {

    private final UserContactRepository contactRepository;
    private final UserRepository userRepository;
    private final ChatPresenceService presenceService;
    private final ProfileService profiles;

    public ContactService(UserContactRepository contactRepository,
                          UserRepository userRepository,
                          ChatPresenceService presenceService) {
        this(contactRepository,userRepository,presenceService,null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public ContactService(UserContactRepository contactRepository,UserRepository userRepository,
                          ChatPresenceService presenceService,ProfileService profiles) {
        this.profiles=profiles;
        this.contactRepository = contactRepository;
        this.userRepository = userRepository;
        this.presenceService = presenceService;
    }

    @Transactional(readOnly = true)
    public List<ChatUserDto> getContacts(String currentUserId) {
        List<UserContact> contacts = contactRepository.findByUserIdWithContactUser(currentUserId);
        Set<String> onlineUsernames = profiles==null?safeGetOnlineUsers():Set.of();
        var visible=profiles==null?Map.<String,ProfileService.LegacyPresence>of():
            profiles.legacyPresence(currentUserId,contacts.stream().map(UserContact::getContactUserId).toList());

        return contacts.stream()
                .filter(uc->uc.getContactUser()!=null)
                .map(uc -> {
                    User u = uc.getContactUser();
                    boolean online = onlineUsernames.contains(u.getName());
                    ChatUserDto dto=toDto(u,online);
                    if(profiles!=null) restrictPresence(dto,visible.get(u.getId()));
                    return dto;
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public ChatUserDto addContact(User currentUser, AddContactRequest request) {
        String raw = request.getUsernameOrEmail().trim();
        String query = raw.startsWith("@") ? raw.substring(1).trim() : raw;
        if(query.isBlank())throw new BadRequestException("Login yoki emailni kiriting");
        User targetUser = userRepository.findByNameOrEmail(query)
                .orElseThrow(() -> new ResourceNotFoundException("Foydalanuvchi topilmadi: " + query));

        if (targetUser.getId().equals(currentUser.getId())) {
            throw new BadRequestException("O'zingizni kontakt sifatida qo'sha olmaysiz");
        }
        String targetId=targetUser.getId();
        var locked=ChatBlockService.lockUsers(userRepository,currentUser.getId(),targetId);
        targetUser=locked.get(targetId);
        if (targetUser==null||!targetUser.canAuthenticate()||!locked.containsKey(currentUser.getId())||
                userRepository.chatBlocked(currentUser.getId(),targetId))throw new ResourceNotFoundException("Foydalanuvchi topilmadi");

        if (contactRepository.existsByUserIdAndContactUserId(currentUser.getId(), targetUser.getId())) {
            throw new ConflictException("Ushbu foydalanuvchi allaqachon kontaktlaringiz ro'yxatida mavjud");
        }

        UserContact contact = UserContact.builder()
                .userId(currentUser.getId())
                .contactUserId(targetUser.getId())
                .build();
        contactRepository.save(contact);

        ChatUserDto dto=toDto(targetUser,profiles==null&&presenceService.isOnline(targetUser.getName()));
        if(profiles!=null)restrictPresence(dto,profiles.legacyPresence(currentUser.getId(),Set.of(targetUser.getId())).get(targetUser.getId()));
        return dto;
    }

    @Transactional
    public void deleteContact(User currentUser, String contactUserId) {
        contactRepository.deleteByUserIdAndContactUserId(currentUser.getId(), contactUserId);
    }

    private Set<String> safeGetOnlineUsers() {
        try {
            return presenceService.getOnlineUsers();
        } catch (Exception e) {
            // Presence is advisory. Do not retry N peers after a failed batch.
            return Collections.emptySet();
        }
    }

    private static void restrictPresence(ChatUserDto dto,ProfileService.LegacyPresence value){
        dto.setOnline(value!=null&&value.online());
        dto.setLastSeenAt(value==null?null:value.lastSeenAt());
    }

    private ChatUserDto toDto(User user, boolean online) {
        return ChatUserDto.builder()
                .id(user.getId())
                .name(user.getName())
                .fullName(user.getFullName() != null ? user.getFullName() : user.getName())
                .online(online)
                .lastSeenAt(user.getLastSeenAt())
                .build();
    }
}
