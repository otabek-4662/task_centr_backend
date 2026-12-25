package com.taskcenter.model;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
@Entity
@Table(name="chat_blocks",uniqueConstraints=@UniqueConstraint(columnNames={"blocker_id","blocked_id"}))
@Getter @Setter @NoArgsConstructor
public class ChatBlock {
    @Id private String id;
    @Column(nullable=false) private String blockerId;
    @Column(nullable=false) private String blockedId;
    @Column(nullable=false) private LocalDateTime createdAt;
}
