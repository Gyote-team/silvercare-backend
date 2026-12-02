package com.gyote.silvercare.schedule.domain;

import java.time.Instant;
import java.time.LocalDate;

/** 단일 일정 또는 한 복약 시간대의 반복 규칙이다. 날짜는 한국 시간 기준이다. */
public record ScheduleInput(
        String title,
        ScheduleType scheduleType,
        Instant startsAt,
        Instant endsAt,
        RepeatFrequency repeatFrequency,
        Integer repeatInterval,
        LocalDate repeatUntil,
        Boolean notificationEnabled) {
    /** 알림 설정을 생략한 기존 호출은 생성 시 기본값, 수정 시 기존 설정을 유지한다. */
    public ScheduleInput(String title, ScheduleType type, Instant startsAt, Instant endsAt,
            RepeatFrequency frequency, Integer interval, LocalDate until) {
        this(title, type, startsAt, endsAt, frequency, interval, until, null);
    }
}
