package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;

@Entity @Table(name="xp_focus_receipts",indexes={
    @Index(name="idx_xp_focus_user_day",columnList="user_id,reward_day"),
    @Index(name="idx_xp_focus_user_qual",columnList="user_id,qualified")})
@Getter @NoArgsConstructor(access=AccessLevel.PROTECTED) @AllArgsConstructor @Builder
public class XpFocusReceipt {
    @Id private String timerId;
    @Column(nullable=false) private String userId;
    @Column(nullable=false) private LocalDate rewardDay;
    @Column(nullable=false) private boolean qualified;
    @Column(nullable=false) private boolean rewarded;
    private Long ruleVersion;
}
