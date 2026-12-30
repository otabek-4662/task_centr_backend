package com.taskcenter.repository;

import com.taskcenter.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;


@Repository
public interface NotificationRepository extends JpaRepository<Notification, String> {
    org.springframework.data.domain.Page<Notification> findByUserId(String userId, org.springframework.data.domain.Pageable pageable);

    org.springframework.data.domain.Page<Notification> findByUserIdAndReadFalse(String userId, org.springframework.data.domain.Pageable pageable);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Notification n SET n.read = true WHERE n.userId = :userId AND n.read = false")
    int markAllAsReadByUserId(@Param("userId") String userId);
}
