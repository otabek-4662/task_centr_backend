package com.taskcenter.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="xp_inventory_items",uniqueConstraints=@UniqueConstraint(name="uk_xp_inventory_owner_code",columnNames={"user_id","code"}))
@Getter @NoArgsConstructor(access=AccessLevel.PROTECTED) @AllArgsConstructor @Builder
public class XpInventoryItem {
    @Id private String id;
    @Column(nullable=false) private String userId;
    @Column(nullable=false,length=40) private String code;
    @Column(nullable=false,length=120) private String name;
    @Column(nullable=false,length=24) private String type;
    @Column(nullable=false) private int pricePaid;
    @Column(nullable=false) private Long catalogVersion;
    @Column(nullable=false) private LocalDateTime acquiredAt;
    @Setter @Column(nullable=false) private boolean equipped;
}
