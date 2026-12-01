package com.taskcenter.repository;

import com.taskcenter.model.PlatformAuditEntry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlatformAuditRepository extends JpaRepository<PlatformAuditEntry, Long> {
}
