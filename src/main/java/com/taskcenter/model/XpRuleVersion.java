package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="xp_rule_versions")
@Getter @NoArgsConstructor(access=AccessLevel.PROTECTED) @AllArgsConstructor
@Builder
public class XpRuleVersion {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    private Integer focusXp;
    private Integer focusMinimumMinutes;
    private Integer focusDailyLimit;
    @Column(length=4096) private String levelThresholds;
    @Column(nullable=false) private String actorId;
    @Column(nullable=false,length=500) private String reason;
    @Column(nullable=false) private LocalDateTime createdAt;
}
