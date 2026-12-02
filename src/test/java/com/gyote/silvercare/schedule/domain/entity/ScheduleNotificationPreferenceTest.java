package com.gyote.silvercare.schedule.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gyote.silvercare.schedule.domain.RepeatFrequency;
import com.gyote.silvercare.schedule.domain.ScheduleInput;
import com.gyote.silvercare.schedule.domain.ScheduleStatus;
import com.gyote.silvercare.schedule.domain.ScheduleType;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ScheduleNotificationPreferenceTest {
    private final UUID actor = UUID.randomUUID();

    @Test
    void newMedicationDefaultsToEnabledWithoutAnExplicitPreference() {
        assertThat(create(ScheduleType.MEDICATION, null).isNotificationEnabled()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = ScheduleType.class, names = "MEDICATION", mode = EnumSource.Mode.EXCLUDE)
    void newNonMedicationDefaultsToDisabled(ScheduleType type) {
        assertThat(create(type, null).isNotificationEnabled()).isFalse();
    }

    @Test
    void omittedUpdatePreservesDisabledMedicationAndTypeChangesReinitializeIt() {
        var schedule = create(ScheduleType.MEDICATION, false);
        schedule.update(input(ScheduleType.MEDICATION, null), ScheduleStatus.SCHEDULED, actor);
        assertThat(schedule.isNotificationEnabled()).isFalse();
        schedule.update(input(ScheduleType.PERSONAL, null), ScheduleStatus.SCHEDULED, actor);
        assertThat(schedule.isNotificationEnabled()).isFalse();
        schedule.update(input(ScheduleType.MEDICATION, null), ScheduleStatus.SCHEDULED, actor);
        assertThat(schedule.isNotificationEnabled()).isTrue();
    }

    private Schedule create(ScheduleType type, Boolean enabled) {
        return Schedule.create(UUID.randomUUID(), null, 0, input(type, enabled), actor);
    }

    private ScheduleInput input(ScheduleType type, Boolean enabled) {
        return new ScheduleInput("검증 일정", type, Instant.parse("2026-12-03T00:00:00Z"),
                null, RepeatFrequency.NONE, 1, null, enabled);
    }
}
