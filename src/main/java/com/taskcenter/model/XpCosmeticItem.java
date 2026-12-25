package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/** Current purchasable catalog version. Type cannot change for a code. */
@Entity @Table(name="xp_cosmetic_items")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class XpCosmeticItem {
    @Id @Column(length=40) private String code;
    @Column(nullable=false,length=120) private String name;
    @Column(nullable=false,length=24) private String type;
    @Column(length=300) private String description;
    @Column(nullable=false) private int priceXp;
    @Column(nullable=false) private boolean active;
    private LocalDateTime expiresAt;
    @Column(length=40) private String requiredAchievement;
    private Integer requiredLevel;
    @Column(nullable=false) private Long catalogVersion;
}
