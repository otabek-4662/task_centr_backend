package com.taskcenter.model;
import jakarta.persistence.*;
import lombok.*;
@Entity @Table(name="chat_hidden_messages",uniqueConstraints=@UniqueConstraint(columnNames={"user_id","message_id"}))
@Getter @Setter @NoArgsConstructor
public class ChatHiddenMessage {
    @Id private String id;
    @Column(nullable=false) private String userId;
    @Column(nullable=false) private String messageId;
}
