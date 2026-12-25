package com.taskcenter.model;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Entity @Table(name="user_profiles")
@Getter @Setter @NoArgsConstructor
public class UserProfile {
    public enum Audience { ALL, CONTACTS, WORKSPACE, SELF }
    @Id @Column(name="user_id") private String userId;
    @Column(length=160) private String bio;
    @Column(length=60) private String profession;
    @Column(length=60) private String city;
    @Column(length=2048) private String links;
    @Column(name="status_emoji",length=32) private String statusEmoji;
    @Column(name="status_text",length=80) private String statusText;
    @Column(name="status_busy",nullable=false) private boolean statusBusy;
    @Column(name="status_expires_at") private LocalDateTime statusExpiresAt;
    @Column(name="status_audience",length=16) @Enumerated(EnumType.STRING) private Audience statusAudience;
    @ElementCollection
    @CollectionTable(name="profile_visibility",joinColumns=@JoinColumn(name="user_id"))
    @MapKeyColumn(name="field_name",length=40)
    @Column(name="audience",length=16,nullable=false) @Enumerated(EnumType.STRING)
    private Map<String,Audience> visibility=new HashMap<>();
    public UserProfile(String id){this.userId=id;}
}
