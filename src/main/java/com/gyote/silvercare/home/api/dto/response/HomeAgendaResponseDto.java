package com.gyote.silvercare.home.api.dto.response;

import com.gyote.silvercare.schedule.domain.ScheduleType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record HomeAgendaResponseDto(
        UUID patientId,
        String name,
        long todayScheduleCount,
        long remainingTodayCount,
        List<SchedulePreviewResponseDto> upcomingSchedules) {
    public record SchedulePreviewResponseDto(
            UUID scheduleId, String title, ScheduleType scheduleType, Instant nextOccurrenceAt) {}
}
