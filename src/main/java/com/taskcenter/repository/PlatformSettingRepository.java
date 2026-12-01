package com.taskcenter.repository;

import com.taskcenter.model.PlatformSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlatformSettingRepository extends JpaRepository<PlatformSetting, PlatformSetting.Key> {
}
