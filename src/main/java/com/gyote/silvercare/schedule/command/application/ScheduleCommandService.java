package com.gyote.silvercare.schedule.command.application;

import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.global.exception.GlobalErrorCode;
import com.gyote.silvercare.notification.domain.repository.MedicationNotificationRepository;
import com.gyote.silvercare.schedule.domain.ScheduleAccessPolicy;
import com.gyote.silvercare.schedule.domain.ScheduleInput;
import com.gyote.silvercare.schedule.domain.ScheduleStatus;
import com.gyote.silvercare.schedule.domain.entity.Schedule;
import com.gyote.silvercare.schedule.domain.repository.ScheduleRepository;
import com.gyote.silvercare.schedule.error.ScheduleErrorCode;
import com.gyote.silvercare.user.domain.User;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.Objects;

@Service
@Transactional
public class ScheduleCommandService {
    private final ScheduleRepository schedules;
    private final ScheduleAccessPolicy access;
    private final MedicationNotificationRepository reminders;

    public ScheduleCommandService(ScheduleRepository schedules, ScheduleAccessPolicy access,
            MedicationNotificationRepository reminders) {
        this.schedules = schedules;
        this.access = access;
        this.reminders = reminders;
    }

    /** 후보 없이도 본인 또는 ACTIVE 보호자가 수동 일정을 생성한다. */
    public UUID create(User actor, UUID patientId, ScheduleInput input) {
        UUID target = access.requireWritablePatient(actor, patientId);
        return schedules
                .saveAndFlush(Schedule.create(target, null, 0, input, actor.getId()))
                .getId();
    }

    /** 최신 버전에서만 반복 전체와 완료·취소 상태를 수정한다. */
    public UUID update(
            User actor,
            UUID id,
            UUID patientId,
            ScheduleInput input,
            ScheduleStatus status,
            Long version) {
        Schedule row = require(actor, id);
        if (patientId != null && !patientId.equals(row.getPatientId()))
            throw new BusinessException(GlobalErrorCode.INVALID_REQUEST);
        requireVersion(row, version);
        Schedule.validate(input);
        boolean invalidate = Boolean.FALSE.equals(input.notificationEnabled())
                || row.getScheduleType() != input.scheduleType()
                || !Objects.equals(row.getStartsAt(), input.startsAt())
                || row.getRepeatFrequency() != input.repeatFrequency()
                || row.getRepeatInterval() != input.repeatInterval()
                || !Objects.equals(row.getRepeatUntil(), input.repeatUntil())
                || row.getStatus() != status;
        row.update(input, status, actor.getId());
        schedules.flush();
        if (invalidate) reminders.cancelPendingForSchedule(id);
        return row.getId();
    }

    /** 반복 전체를 버전 확인 후 삭제하고 승인 후보는 재승인하지 않는다. */
    public void delete(User actor, UUID id, Long version) {
        Schedule row = require(actor, id);
        requireVersion(row, version);
        row.delete(actor.getId());
        schedules.flush();
        reminders.cancelPendingForSchedule(id);
    }

    private Schedule require(User actor, UUID id) {
        Schedule row =
                schedules
                        .findForNotificationUpdate(id)
                        .filter(value -> value.getDeletedAt() == null)
                        .orElseThrow(() -> new BusinessException(ScheduleErrorCode.NOT_FOUND));
        access.requireWritablePatient(actor, row.getPatientId());
        return row;
    }

    private void requireVersion(Schedule row, Long version) {
        if (version == null || version < 0)
            throw new BusinessException(GlobalErrorCode.INVALID_REQUEST);
        if (row.getVersion() != version) throw new BusinessException(ScheduleErrorCode.CONFLICT);
    }
}
