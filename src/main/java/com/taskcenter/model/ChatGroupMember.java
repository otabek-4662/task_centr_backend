package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name="chat_group_members",uniqueConstraints=@UniqueConstraint(columnNames={"group_id","user_id"}))
@Getter @Setter @NoArgsConstructor
public class ChatGroupMember {
    public enum Role { OWNER, ADMIN, MEMBER }
    public enum State { INVITED, REQUESTED, ACTIVE, REMOVED, LEFT }
    @Id private String id;
    @Column(nullable=false) private String groupId;
    @Column(nullable=false) private String userId;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private Role role;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private State state;
    @Column(nullable=false) private int rights;
    private LocalDateTime joinedAt;
    private String invitedById;
}
