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

/** 반복 회차의 한국 날짜까지 검사하며 한 번에 최대 200행만 읽는다. */
final class SchedulePeriodQuery {
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    record Result(List<Schedule> items, long totalCount, boolean hasNext) {}

    static Result find(ScheduleRepository repository, UUID patient, LocalDate from, LocalDate to,
            int page, int size, ScheduleCursor cursor) {
        LocalDate firstDay = from == null ? LocalDate.of(2000, 1, 1) : from;
        Instant first = firstDay.atStartOfDay(ZONE).toInstant();
        Instant end = (to == null ? LocalDate.of(2101, 1, 1) : to.plusDays(1)).atStartOfDay(ZONE).toInstant();
        Instant scanTime = Instant.parse("1900-01-01T00:00:00Z");
        UUID scanId = new UUID(0, 0);
        var items = new ArrayList<Schedule>();
        long total = 0, eligible = 0, offset = (long) page * size;
        while (true) {
            var batch = repository.findPeriodCandidates(patient, first, end, firstDay, scanTime, scanId, PageRequest.of(0, 200));
            for (Schedule row : batch) {
                if (!occursIn(row, first, end)) continue;
                total++;
                boolean after = cursor == null || row.getStartsAt().isAfter(cursor.startsAt())
                        || (row.getStartsAt().equals(cursor.startsAt()) && row.getId().toString().compareTo(cursor.id().toString()) > 0);
                if (after && eligible++ >= offset && items.size() < size) items.add(row);
            }
            if (batch.size() < 200) break;
            Schedule last = batch.get(batch.size() - 1);
            scanTime = last.getStartsAt(); scanId = last.getId();
        }
        return new Result(items, total, eligible > offset + size);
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
