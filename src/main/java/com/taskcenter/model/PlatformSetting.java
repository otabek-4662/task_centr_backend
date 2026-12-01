package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "platform_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PlatformSetting {
    public enum Key {
        REGISTRATION, TELEGRAM, EMAIL, WORKSPACE_CREATION, MAINTENANCE
    }

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 50)
    private Key name;

    @Column(nullable = false)
    private boolean enabled;
}
