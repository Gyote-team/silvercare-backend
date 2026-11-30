package com.gyote.silvercare.notification.infrastructure;

import com.gyote.silvercare.notification.command.application.MedicationReminderCommandService;
import com.gyote.silvercare.notification.domain.repository.MedicationNotificationRepository;
import com.gyote.silvercare.schedule.domain.repository.ScheduleRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.*;

@Service
public class MedicationReminderRunner {
    private final ScheduleRepository schedules;
    private final MedicationReminderCommandService commands;
    private final MedicationNotificationRepository deliveries;

    public MedicationReminderRunner(
            ScheduleRepository s,
            MedicationReminderCommandService c,
            MedicationNotificationRepository d) {
        schedules = s;
        commands = c;
        deliveries = d;
    }

    /** 서버 시각 기준 대상 일정을 페이지로 처리하고, 실패와 분리한 대기 푸시를 보낸다. */
    public int run() {
        Instant now = Instant.now();
        int generated = 0;
        for (int page = 0; ; page++) {
            var ids =
                    schedules.findMedicationNotificationCandidates(
                            now.minus(MedicationReminderCommandService.GRACE),
                            now,
                            now.minus(MedicationReminderCommandService.GRACE)
                                    .atZone(ZoneId.of("Asia/Seoul"))
                                    .toLocalDate(),
                            PageRequest.of(page, 100));
            for (var id : ids) generated += commands.generate(id, now);
            if (ids.size() < 100) break;
        }
        for (var id : deliveries.findPushPending(PageRequest.of(0, 100))) commands.send(id);
        return generated;
    }
}
