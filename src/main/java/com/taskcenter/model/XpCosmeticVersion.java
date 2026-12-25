package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/** Immutable administrator configuration/audit snapshot. */
@Entity @Table(name="xp_cosmetic_versions")
@Getter @NoArgsConstructor(access=AccessLevel.PROTECTED) @AllArgsConstructor @Builder
public class XpCosmeticVersion {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false,length=40) private String code;
    @Column(nullable=false,length=120) private String name;
    @Column(nullable=false,length=24) private String type;
    @Column(length=300) private String description;
    @Column(nullable=false) private int priceXp;
    @Column(nullable=false) private boolean active;
    private LocalDateTime expiresAt;
    @Column(length=40) private String requiredAchievement;
    private Integer requiredLevel;
    @Column(nullable=false) private String actorId;
    @Column(nullable=false,length=500) private String reason;
    @Column(nullable=false) private LocalDateTime createdAt;
}
