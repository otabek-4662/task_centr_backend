package com.taskcenter.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.taskcenter.util.AppTime;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.Where;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "users", indexes = {
    @Index(name = "idx_users_email", columnList = "email"),
    @Index(name = "idx_users_name", columnList = "name")
})
@SQLDelete(sql = "UPDATE users SET deleted_at = CURRENT_TIMESTAMP WHERE id = ?")
@Where(clause = "deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User implements UserDetails {
    public static final String DELETED_NAME = "O‘chirilgan foydalanuvchi";

    @Id
    private String id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(name = "full_name")
    private String fullName;

    @Column(nullable = false, unique = true)
    private String email;

    @JsonIgnore
    private String password;

    @JsonIgnore
    @Column(name = "account_number", insertable = false, updatable = false, unique = true)
    private Long accountNumber;

    @JsonIgnore
    @Column(name = "auth_trial_expires_at")
    private LocalDateTime authTrialExpiresAt;

    @JsonIgnore
    @ColumnDefault("true")
    @Column(name = "auth_channel_required", insertable = false, updatable = false, nullable = false)
    private boolean authChannelRequired;

    @JsonIgnore
    @Column(name = "auth_credentials_configured")
    private Boolean authCredentialsConfigured;

    @JsonIgnore
    @Column(name = "auth_two_factor_enabled", nullable = false)
    private boolean authTwoFactorEnabled;

    @JsonIgnore
    @ColumnDefault("false")
    @Column(name = "auth_legacy_revoked", nullable = false, updatable = false)
    private boolean authLegacyRevoked;

    @Column(name = "telegram_chat_id")
    private Long telegramChatId;

    @JsonIgnore
    @Column(name = "telegram_link_token")
    private String telegramLinkToken;

    @JsonIgnore
    @Column(name = "telegram_link_token_expires_at")
    private LocalDateTime telegramLinkTokenExpiresAt;

    @JsonIgnore
    @Column(name = "calendar_token", unique = true)
    private String calendarToken;

    @Column(name = "telegram_notify_assigned", nullable = false)
    @Builder.Default
    private boolean telegramNotifyAssigned = true;

    @Column(name = "telegram_notify_comments", nullable = false)
    @Builder.Default
    private boolean telegramNotifyComments = true;

    @Column(name = "telegram_notify_deadlines", nullable = false)
    @Builder.Default
    private boolean telegramNotifyDeadlines = true;

    @Column(name = "telegram_daily_digest", nullable = false)
    @Builder.Default
    private boolean telegramDailyDigest = true;

    @Column(name = "telegram_quiet_start")
    private java.time.LocalTime telegramQuietStart;

    @Column(name = "telegram_quiet_end")
    private java.time.LocalTime telegramQuietEnd;

    @Column(name = "telegram_notify_moves", nullable = false)
    @Builder.Default
    private boolean telegramNotifyMoves = true;

    @Column(name = "telegram_notify_invites", nullable = false)
    @Builder.Default
    private boolean telegramNotifyInvites = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private Role role = Role.USER;

    @Column(name = "created_by")
    private String createdBy;

    @Column(name = "updated_by")
    private String updatedBy;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @JsonIgnore
    @Column(name = "finalized_at", insertable = false, updatable = false)
    private LocalDateTime finalizedAt;

    @Column(nullable = false, updatable = false)
    private boolean blocked;

    @Column(nullable = false, updatable = false)
    private long authEpoch;

    @JsonIgnore
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;

    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = AppTime.nowUtc().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        }
        if (this.id == null) {
            this.id = java.util.UUID.randomUUID().toString();
        }
        if (this.fullName == null) {
            this.fullName = this.name;
        }
        if (this.email == null) {
            this.email = "user_" + this.id + "@taskcenter.local";
        }
    }

    public enum Role {
        USER, ADMIN
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getUsername() {
        return name;
    }

    @Override
    public boolean isAccountNonExpired() { return true; }
    @Override
    public boolean isAccountNonLocked() { return !blocked; }
    @Override
    public boolean isCredentialsNonExpired() { return true; }
    @Override
    public boolean isEnabled() { return deletedAt == null; }

    public boolean needsVerifiedChannel() {
        return authChannelRequired && (authTrialExpiresAt == null || !AppTime.nowUtc().isBefore(authTrialExpiresAt));
    }

    public boolean needsVerifiedChannelForSession(java.time.Instant legacyAccessExpiresAt) {
        return needsVerifiedChannel() && !(authTrialExpiresAt == null && legacyAccessExpiresAt != null
                && AppTime.instant().isBefore(legacyAccessExpiresAt));
    }

    public boolean canAuthenticate() {
        return isEnabled() && isAccountNonLocked();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof User)) return false;
        User other = (User) o;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
