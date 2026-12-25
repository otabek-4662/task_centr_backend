package com.taskcenter.model;
import jakarta.persistence.*;
import lombok.*;
import java.util.UUID;

@Entity @Table(name="profile_follows",uniqueConstraints=@UniqueConstraint(columnNames={"follower_id","followed_id"}))
@Getter @Setter @NoArgsConstructor
public class ProfileFollow {
    @Id private String id;
    @Column(name="follower_id",nullable=false) private String followerId;
    @Column(name="followed_id",nullable=false) private String followedId;
    public ProfileFollow(String follower,String followed){id=UUID.randomUUID().toString();followerId=follower;followedId=followed;}
}
