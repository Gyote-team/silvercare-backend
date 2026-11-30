package com.gyote.silvercare.home.query.model;

import com.gyote.silvercare.schedule.domain.ScheduleType;

import java.time.Instant;
import java.util.UUID;

public record HomeScheduleView(
        UUID scheduleId, String title, ScheduleType scheduleType, Instant nextOccurrenceAt) {}
