package com.gyote.silvercare.notification.domain.repository;

import com.gyote.silvercare.notification.domain.entity.SystemNotification;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 수신자 기준으로 시스템 알림과 미읽음 수를 조회한다. */
public interface SystemNotificationRepository extends JpaRepository<SystemNotification, UUID> {
    List<SystemNotification> findByRecipientUserIdOrderByCreatedAtDescIdDesc(
            UUID recipient, Pageable page);

    Optional<SystemNotification> findByIdAndRecipientUserId(UUID id, UUID recipient);

    long countByRecipientUserIdAndReadAtIsNull(UUID recipient);

    List<SystemNotification> findByRecipientUserIdAndReadAtIsNull(UUID recipient);

    String VISIBLE =
            " n.recipientUserId=:recipient and (n.medicationNotificationId is null or exists"
                + " (select d.id from MedicationNotification d, Schedule s, Patient p, User u where"
                + " d.id=n.medicationNotificationId and s.id=d.scheduleId and s.deletedAt is null"
                + " and s.status<>com.gyote.silvercare.schedule.domain.ScheduleStatus.CANCELLED and"
                + " p.id=s.patientId and u.id=p.userId and"
                + " u.status=com.gyote.silvercare.user.domain.UserStatus.ACTIVE and u.deletedAt is"
                + " null and (p.userId=:recipient or exists (select r.id from CareRelation r where"
                + " r.patientId=p.id and r.caregiverId=:recipient and"
                + " r.status=com.gyote.silvercare.care_relation.domain.CareRelationStatus.ACTIVE))))";

    /** 복약 알림은 현재 연결 권한과 일정 삭제 여부도 검증한다. */
    @org.springframework.data.jpa.repository.Query(
            "select n from SystemNotification n where "
                    + VISIBLE
                    + " order by n.createdAt desc,n.id desc")
    List<SystemNotification> findVisible(
            @org.springframework.data.repository.query.Param("recipient") UUID recipient,
            Pageable page);

    @org.springframework.data.jpa.repository.Query(
            "select count(n) from SystemNotification n where " + VISIBLE + " and n.readAt is null")
    long countUnreadVisible(
            @org.springframework.data.repository.query.Param("recipient") UUID recipient);

    @org.springframework.data.jpa.repository.Query(
            "select n from SystemNotification n where " + VISIBLE + " and n.id=:id")
    Optional<SystemNotification> findVisibleById(
            @org.springframework.data.repository.query.Param("recipient") UUID recipient,
            @org.springframework.data.repository.query.Param("id") UUID id);

    @org.springframework.data.jpa.repository.Query(
            "select n from SystemNotification n where " + VISIBLE + " and n.readAt is null")
    List<SystemNotification> findUnreadVisible(
            @org.springframework.data.repository.query.Param("recipient") UUID recipient);
}
