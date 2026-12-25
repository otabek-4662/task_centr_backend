package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "chat_groups")
@Getter @Setter @NoArgsConstructor
public class ChatGroup {
    @Id private String id;
    @Column(nullable=false) private String ownerId;
    @Column(nullable=false,length=80) private String title;
    @Column(nullable=false,length=500) private String description;
    @Column(nullable=false) private boolean publicGroup;
    @Column(nullable=false) private boolean approvalRequired;
    @Column(nullable=false) private boolean fullHistory;
    @Column(nullable=false) private boolean memberWrite;
    @Column(nullable=false) private boolean memberFiles;
    @Column(nullable=false) private boolean memberReactions;
    @Column(nullable=false) private boolean memberInvite;
    @Column(nullable=false) private boolean memberPin;
    @Column(nullable=false,updatable=false) private LocalDateTime createdAt;
}
