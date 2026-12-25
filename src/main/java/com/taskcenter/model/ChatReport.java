package com.taskcenter.model;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
@Entity @Table(name="chat_reports",uniqueConstraints=@UniqueConstraint(columnNames={"reporter_id","message_id"}))
@Getter @Setter @NoArgsConstructor
public class ChatReport {
    public enum Status { OPEN, DISMISSED, RESOLVED, DELETED }
    @Id private String id;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private ChatMessageType kind;
    @Column(nullable=false) private String scopeKey;
    @Column(nullable=false) private String messageId;
    @Column(nullable=false) private String reporterId;
    @Column(nullable=false) private String authorId;
    @Column(nullable=false,length=2000) private String evidence;
    @Column(nullable=false,length=500) private String reason;
    @Column(nullable=false) private LocalDateTime messageCreatedAt;
    @Column(nullable=false) private LocalDateTime createdAt;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private Status status;
    private String resolvedBy;
    private LocalDateTime resolvedAt;
    @Column(length=500) private String resolution;
}
