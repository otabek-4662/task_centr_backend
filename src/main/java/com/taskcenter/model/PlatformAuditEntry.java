package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "platform_audit_log")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlatformAuditEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String actorId;

    @Column(nullable = false, length = 80)
    private String action;

    @Column(nullable = false)
    private String target;

    @Column(nullable = false)
    private Instant createdAt;

    public PlatformAuditEntry(String actorId, String action, String target) {
        this.actorId = actorId;
        this.action = action;
        this.target = target;
        this.createdAt = Instant.now();
    }
}
