package com.gyote.silvercare.notification.domain.entity;

import jakarta.persistence.*;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor
public class MedicationNotification {
    @Id private UUID id;

    @Column(name = "schedule_id", nullable = false)
    private UUID scheduleId;

    @Column(name = "recipient_user_id", nullable = false)
    private UUID recipientUserId;

    @Column(nullable = false)
    private String channel;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(nullable = false)
    private String status;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "dedup_key", nullable = false, unique = true, length = 200)
    private String dedupKey;

    @Column(name = "subscription_id")
    private UUID subscriptionId;

    @Column(name = "source_notification_id")
    private UUID sourceNotificationId;

    /** 일정·회차·수신자·채널·기기 조합으로 중복 발송 키를 만든다. */
    public static MedicationNotification create(
            UUID schedule,
            UUID recipient,
            Instant at,
            WebPushSubscription subscription,
            UUID source) {
        var n = new MedicationNotification();
        n.id = UUID.randomUUID();
        n.scheduleId = schedule;
        n.recipientUserId = recipient;
        n.scheduledAt = at;
        n.createdAt = Instant.now();
        n.channel = subscription == null ? "IN_APP" : "PUSH";
        n.subscriptionId = subscription == null ? null : subscription.getId();
        n.sourceNotificationId = source;
        n.status = "PENDING";
        n.dedupKey = key(schedule, recipient, at, n.subscriptionId);
        return n;
    }

    /** 같은 회차의 앱 알림 또는 구독별 푸시를 식별한다. */
    public static String key(UUID schedule, UUID recipient, Instant at, UUID subscription) {
        return schedule
                + "|"
                + recipient
                + "|"
                + at
                + "|"
                + (subscription == null ? "IN_APP" : subscription);
    }

    /** 전송이 성공한 시각을 기록한다. */
    public void sent() {
        status = "SENT";
        sentAt = Instant.now();
        failureReason = null;
    }

    /** 내부 예외·구독 주소 없이 고정 실패 코드만 기록한다. */
    public void fail(String reason) {
        status = "FAILED";
        failureReason = reason;
    }

    /** 권한·일정·구독이 사라진 발송 대기를 취소한다. */
    public void cancel() {
        status = "CANCELLED";
    }
}
