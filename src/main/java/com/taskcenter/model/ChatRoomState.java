package com.taskcenter.model;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="chat_room_states",uniqueConstraints=@UniqueConstraint(columnNames={"user_id","kind","scope_key"}))
@Getter @Setter @NoArgsConstructor
public class ChatRoomState {
    public enum NotificationMode { ALL, MENTIONS, MUTED }
    @Id private String id;
    @Column(nullable=false) private String userId;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private ChatMessageType kind;
    @Column(nullable=false) private String scopeKey;
    @Column(nullable=false) private boolean pinned;
    @Column(nullable=false) private boolean archived;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private NotificationMode notificationMode;
    private String lastReadId;
    private LocalDateTime lastReadAt;
}
