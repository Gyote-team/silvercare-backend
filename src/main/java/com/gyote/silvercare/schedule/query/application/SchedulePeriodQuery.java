package com.gyote.silvercare.schedule.query.application;

import com.gyote.silvercare.schedule.domain.RepeatFrequency;
import com.gyote.silvercare.schedule.domain.entity.Schedule;
import com.gyote.silvercare.schedule.domain.repository.ScheduleRepository;
import com.gyote.silvercare.schedule.query.model.ScheduleCursor;
import org.springframework.data.domain.PageRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 반복 회차를 판정하되 요청당 최대 1,000개 후보만 검사하고 마지막 검사 위치에서 이어간다. */
final class SchedulePeriodQuery {
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final int BATCH_SIZE = 200;
    private static final int MAX_BATCHES = 5;
    record Result(List<Schedule> items, boolean hasMore, ScheduleCursor nextPosition) {}

    static Result find(ScheduleRepository repository, UUID patient, LocalDate from, LocalDate to,
            int size, ScheduleCursor cursor) {
        boolean period = from != null || to != null;
        LocalDate firstDay = from == null ? LocalDate.of(2000, 1, 1) : from;
        Instant first = firstDay.atStartOfDay(ZONE).toInstant();
        Instant end = (to == null ? LocalDate.of(2101, 1, 1) : to.plusDays(1)).atStartOfDay(ZONE).toInstant();
        ScheduleCursor scanned = cursor;
        var items = new ArrayList<Schedule>();
        for (int batchNumber = 0; batchNumber < MAX_BATCHES; batchNumber++) {
            var batch = repository.findPeriodCandidates(patient, first, end, firstDay,
                    scanned == null ? Instant.EPOCH : scanned.startsAt(),
                    scanned == null ? new UUID(0, 0) : scanned.id(), period, scanned != null,
                    PageRequest.of(0, BATCH_SIZE));
            for (Schedule row : batch) {
                boolean matches = !period || occursIn(row, first, end);
                // 다음 일치 행은 다음 응답에 남기고, 그 직전까지 검사한 위치를 반환한다.
                if (matches && items.size() == size) return new Result(items, true, scanned);
                scanned = new ScheduleCursor(row.getStartsAt(), row.getId());
                if (matches) items.add(row);
            }
            if (batch.size() < BATCH_SIZE) return new Result(items, false, null);
        }
        return new Result(items, true, scanned);
    }

    private static boolean occursIn(Schedule row, Instant first, Instant end) {
        Instant occurrence = row.getStartsAt();
        if (row.getRepeatFrequency() != RepeatFrequency.NONE && occurrence.isBefore(first)) {
            var start = occurrence.atZone(ZONE);
            long step = (long) row.getRepeatInterval() * (row.getRepeatFrequency() == RepeatFrequency.WEEKLY ? 7 : 1);
            long days = ChronoUnit.DAYS.between(start.toLocalDate(), first.atZone(ZONE).toLocalDate());
            var next = start.plusDays((days / step) * step);
            if (next.toInstant().isBefore(first)) next = next.plusDays(step);
            occurrence = next.toInstant();
        }
        return !occurrence.isBefore(first) && occurrence.isBefore(end)
                && (row.getRepeatUntil() == null || !occurrence.atZone(ZONE).toLocalDate().isAfter(row.getRepeatUntil()));
    }
}
