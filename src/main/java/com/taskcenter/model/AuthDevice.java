package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "auth_devices")
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthDevice {
    @Id private UUID id;
    private String userId;
    private long authEpoch;
    private LocalDateTime expiresAt;
    @Column(length = 64) private String secretHash;
}
