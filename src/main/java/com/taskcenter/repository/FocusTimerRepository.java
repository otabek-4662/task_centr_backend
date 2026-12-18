package com.taskcenter.repository;

import com.taskcenter.model.FocusTimer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FocusTimerRepository extends JpaRepository<FocusTimer, String> {
    Optional<FocusTimer> findByUserIdAndIsActiveTrue(String userId);
    List<FocusTimer> findAllByUserId(String userId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select f from FocusTimer f where f.userId=:userId and f.isActive=true")
    Optional<FocusTimer> findActiveForUpdate(@org.springframework.data.repository.query.Param("userId") String userId);
}
