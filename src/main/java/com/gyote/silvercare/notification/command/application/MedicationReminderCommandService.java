package com.gyote.silvercare.notification.command.application;

import com.gyote.silvercare.notification.domain.*;
import com.gyote.silvercare.notification.domain.entity.*;
import com.gyote.silvercare.notification.domain.repository.*;
import com.gyote.silvercare.notification.infrastructure.WebPushGateway;
import com.gyote.silvercare.schedule.domain.*;
import com.gyote.silvercare.schedule.domain.repository.ScheduleRepository;
import com.gyote.silvercare.schedule.query.application.ScheduleQueryService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.UUID;

@Service
public class MedicationReminderCommandService {
    public static final Duration GRACE = Duration.ofMinutes(5);
    private final ScheduleRepository schedules;
    private final MedicationNotificationRepository deliveries;
    private final SystemNotificationRepository notices;
    private final WebPushSubscriptionRepository subscriptions;
    private final MedicationRecipientPolicy recipients;
    private final WebPushGateway push;

    public MedicationReminderCommandService(
            ScheduleRepository s,
            MedicationNotificationRepository d,
            SystemNotificationRepository n,
            WebPushSubscriptionRepository w,
            MedicationRecipientPolicy p,
            WebPushGateway g) {
        schedules = s;
        deliveries = d;
        notices = n;
        subscriptions = w;
        recipients = p;
        push = g;
    }

    /** 일정 행 잠금 안에서 지연 허용 구간의 회차를 앱 알림과 구독별 발송 대기로 원자 생성한다. */
    @Transactional
    public int generate(UUID id, Instant now) {
        var s = schedules.findForNotificationUpdate(id).orElse(null);
        if (s == null
                || s.getDeletedAt() != null
                || !s.isNotificationEnabled()
                || s.getStatus() != ScheduleStatus.SCHEDULED
                || s.getScheduleType() != ScheduleType.MEDICATION) return 0;
        Instant at = ScheduleQueryService.nextOccurrence(s, now.minus(GRACE));
        if (at == null || at.isBefore(now.minus(GRACE)) || at.isAfter(now)) return 0;
        int count = 0;
        for (var user : recipients.recipients(s.getPatientId())) {
            if (deliveries.existsByDedupKey(MedicationNotification.key(id, user.getId(), at, null)))
                continue;
            var delivery =
                    deliveries.save(
                            MedicationNotification.create(id, user.getId(), at, null, null));
            String path =
                    "/schedules/"
                            + id
                            + (user.getRole() == com.gyote.silvercare.user.domain.UserRole.CAREGIVER
                                    ? "?patientId=" + s.getPatientId()
                                    : "");
            var notice = SystemNotification.medication(user.getId(), path, delivery.getId());
            notices.save(notice);
            delivery.sent();
            count++;
            if (push.enabled())
                for (var subscription :
                        subscriptions.findByRecipientUserIdAndActiveTrue(user.getId()))
                    deliveries.save(
                            MedicationNotification.create(
                                    id, user.getId(), at, subscription, notice.getId()));
        }
        return count;
    }

    /** 대기 푸시를 잠그고 일정·연결·구독을 재검증한 뒤 한 번 전송한다. 실패는 앱 알림과 분리해 보존한다. */
    @Transactional
    public void send(UUID id) {
        var scheduleId = deliveries.findScheduleIdById(id).orElse(null);
        if (scheduleId == null) return;
        // 생성·수정과 같은 순서로 일정 → 발송 행을 잠가 교착과 설정 변경 후 발송을 막는다.
        var s = schedules.findForNotificationUpdate(scheduleId).orElse(null);
        var d = deliveries.findForUpdate(id).orElse(null);
        if (d == null || !d.getStatus().equals("PENDING") || !d.getChannel().equals("PUSH")) return;
        var sub = subscriptions.findById(d.getSubscriptionId()).orElse(null);
        if (s == null
                || s.getDeletedAt() != null
                || !s.isNotificationEnabled()
                || s.getStatus() != ScheduleStatus.SCHEDULED
                || s.getScheduleType() != ScheduleType.MEDICATION
                || sub == null
                || !sub.isActive()
                || !sub.getRecipientUserId().equals(d.getRecipientUserId())
                || !d.getScheduledAt()
                        .equals(ScheduleQueryService.nextOccurrence(s, d.getScheduledAt()))
                || !recipients.canReceive(s.getPatientId(), d.getRecipientUserId())
                || d.getScheduledAt().isBefore(Instant.now().minus(GRACE))) {
            d.cancel();
            return;
        }
        if (!push.enabled()) {
            d.cancel();
            return;
        }
        try {
            int status = push.send(sub, d.getSourceNotificationId(), d.getRecipientUserId());
            if (status >= 200 && status < 300) d.sent();
            else {
                d.fail("PUSH_REJECTED");
                if (status == 404 || status == 410) sub.disable();
            }
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            d.fail("PUSH_DELIVERY_FAILED");
        }
    }
}
