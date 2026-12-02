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

    /** 발송과 일정 변경의 잠금 순서를 맞추기 위한 일정 식별자만 조회한다. */
    @Query("select n.scheduleId from MedicationNotification n where n.id=:id")
    Optional<UUID> findScheduleIdById(@Param("id") UUID id);

    /** 설정·시간 변경 전에 대기하던 푸시를 취소하고 이미 발송된 이력은 보존한다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update MedicationNotification n set n.status='CANCELLED' where n.scheduleId=:scheduleId and n.status='PENDING'")
    int cancelPendingForSchedule(@Param("scheduleId") UUID scheduleId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from MedicationNotification n where n.id=:id")
    Optional<MedicationNotification> findForUpdate(@Param("id") UUID id);

    @Query(
            "select n.id from MedicationNotification n where n.channel='PUSH' and"
                    + " n.status='PENDING' order by n.createdAt,n.id")
    List<UUID> findPushPending(Pageable page);
}
