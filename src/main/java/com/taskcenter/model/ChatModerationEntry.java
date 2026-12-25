package com.taskcenter.model;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="chat_moderation_entries")
@Getter @Setter @NoArgsConstructor
public class ChatModerationEntry {
    @Id private String id;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private ChatMessageType kind;
    @Column(nullable=false) private String scopeKey;
    @Column(nullable=false) private String actorId;
    @Column(nullable=false,length=40) private String action;
    @Column(nullable=false) private String targetId;
    @Column(nullable=false) private LocalDateTime createdAt;
    @Column(nullable=false) private LocalDateTime targetAt;
}
