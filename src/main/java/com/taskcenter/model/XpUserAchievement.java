package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="xp_user_achievements",uniqueConstraints={
    @UniqueConstraint(name="uk_xp_award_owner_code",columnNames={"user_id","code"}),
    @UniqueConstraint(name="uk_xp_award_owner_pin",columnNames={"user_id","pinned_position"})})
@Getter @NoArgsConstructor(access=AccessLevel.PROTECTED) @AllArgsConstructor @Builder
public class XpUserAchievement {
    @Id private String id;
    @Column(nullable=false) private String userId;
    @Column(nullable=false,length=40) private String code;
    @Column(nullable=false,length=120) private String name;
    @Column(nullable=false) private LocalDateTime earnedAt;
    @Setter private Integer pinnedPosition;
}
