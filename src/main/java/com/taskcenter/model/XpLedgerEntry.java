package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/** Append-only: edits/deletes are deliberately not exposed by any service. */
@Entity @Table(name="xp_ledger_entries",indexes=@Index(name="idx_xp_ledger_owner",columnList="user_id,earned_at,id"))
@Getter @NoArgsConstructor(access=AccessLevel.PROTECTED) @AllArgsConstructor @Builder
public class XpLedgerEntry {
    @Id @Column(length=255) private String id;
    @Column(nullable=false) private String userId;
    @Column(nullable=false,length=24) private String kind;
    @Column(nullable=false) private long amount;
    @Column(nullable=false) private LocalDateTime earnedAt;
    @Column(nullable=false,length=500) private String reason;
    private Long ruleVersion;
    private String actorId;
}
