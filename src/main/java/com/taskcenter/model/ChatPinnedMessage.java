package com.taskcenter.model;
import jakarta.persistence.*;
import lombok.*;
@Entity @Table(name="chat_pinned_messages",uniqueConstraints=@UniqueConstraint(columnNames={"kind","scope_key"}))
@Getter @Setter @NoArgsConstructor
public class ChatPinnedMessage {
    @Id private String id;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private ChatMessageType kind;
    @Column(nullable=false) private String scopeKey;
    @Column(nullable=false) private String messageId;
    @Column(nullable=false) private String pinnedBy;
}
