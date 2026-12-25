package com.taskcenter.model;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity @Table(name="profile_friendships",uniqueConstraints=@UniqueConstraint(columnNames={"low_id","high_id"}))
@Getter @Setter @NoArgsConstructor
public class ProfileFriendship {
    public enum State { PENDING,ACCEPTED,DECLINED,CANCELLED,REMOVED }
    @Id private String id;
    @Column(name="low_id",nullable=false) private String lowId;
    @Column(name="high_id",nullable=false) private String highId;
    @Column(name="requester_id",nullable=false) private String requesterId;
    @Column(nullable=false,length=16) @Enumerated(EnumType.STRING) private State state;
    @Column(name="updated_at",nullable=false) private LocalDateTime updatedAt;
    public ProfileFriendship(String a,String b,LocalDateTime now){
        id=UUID.randomUUID().toString();lowId=a.compareTo(b)<0?a:b;highId=a.compareTo(b)<0?b:a;
        requesterId=a;state=State.PENDING;updatedAt=now;
    }
}
