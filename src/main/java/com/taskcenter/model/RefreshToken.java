package com.taskcenter.model;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "refresh_tokens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshToken {
    @Id
    private String id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    private java.util.UUID sessionId;

    @Column(nullable = false)
    private long authEpoch;

    @Column(nullable = false, unique = true)
    private String token;

    @Column(name = "expiry_date", nullable = false)
    private LocalDateTime expiryDate;

    @Builder.Default
    @Column(nullable = false)
    private Boolean revoked = false;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "replaced_by_token")
    private String replacedByToken;

    @Column(name = "recovery_key_hash", length = 64)
    private String recoveryKeyHash;

    @PrePersist
    public void prePersist() {
        if (this.id == null) {
            this.id = java.util.UUID.randomUUID().toString();
        }
        if (this.createdAt == null) {
            this.createdAt = com.taskcenter.util.AppTime.nowUtc();
        }
        if (this.revoked == null) {
            this.revoked = false;
        }
    }
}
