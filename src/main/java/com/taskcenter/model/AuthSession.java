package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "auth_sessions")
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthSession {
    @Id private UUID id;
    private String userId;
    private long authEpoch;
    private LocalDateTime expiresAt;
    private UUID deviceId;
    @Column(length = 100) private String deviceName;
    @Column(length = 40) private String os;
    @Column(length = 40) private String browser;
    @Column(length = 80) private String location;
    private LocalDateTime lastActiveAt;
    private LocalDateTime revokedAt;
}
