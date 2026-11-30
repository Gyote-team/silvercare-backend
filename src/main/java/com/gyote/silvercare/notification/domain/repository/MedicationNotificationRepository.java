package com.gyote.silvercare.notification.domain.repository;

import com.gyote.silvercare.notification.domain.entity.MedicationNotification;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.*;

public interface MedicationNotificationRepository
        extends JpaRepository<MedicationNotification, UUID> {
    boolean existsByDedupKey(String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from MedicationNotification n where n.id=:id")
    Optional<MedicationNotification> findForUpdate(@Param("id") UUID id);

    @Query(
            "select n.id from MedicationNotification n where n.channel='PUSH' and"
                    + " n.status='PENDING' order by n.createdAt,n.id")
    List<UUID> findPushPending(Pageable page);
}
