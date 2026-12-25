package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/** Immutable catalog record; a changed milestone requires a new code. */
@Entity @Table(name="xp_achievement_rules")
@Getter @NoArgsConstructor(access=AccessLevel.PROTECTED) @AllArgsConstructor @Builder
public class XpAchievementRule {
    @Id @Column(length=40) private String code;
    @Column(nullable=false,length=120) private String name;
    @Column(nullable=false) private int focusSessions;
    private Integer xpBonus;
    @Column(nullable=false) private String actorId;
    @Column(nullable=false,length=500) private String reason;
    @Column(nullable=false) private LocalDateTime createdAt;
}
