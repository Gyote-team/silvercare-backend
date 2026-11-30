package com.gyote.silvercare.notification.infrastructure;

import org.slf4j.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.*;

@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "silvercare.medication", name = "enabled", havingValue = "true")
public class MedicationReminderScheduler {
    private static final Logger log = LoggerFactory.getLogger(MedicationReminderScheduler.class);
    private final MedicationReminderRunner runner;

    public MedicationReminderScheduler(MedicationReminderRunner r) {
        runner = r;
    }

    /** 일시적 DB 장애는 다음 주기에 재확인하되 건강정보와 내부 예외는 로그에 남기지 않는다. */
    @Scheduled(fixedDelayString = "${silvercare.medication.poll-ms:30000}")
    public void process() {
        try {
            runner.run();
        } catch (RuntimeException e) {
            log.warn("MEDICATION_NOTIFICATION_RUN_FAILED");
        }
    }
}
