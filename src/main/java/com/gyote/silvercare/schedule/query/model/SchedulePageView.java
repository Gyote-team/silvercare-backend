package com.gyote.silvercare.schedule.query.model;

import java.util.List;

public record SchedulePageView(List<ScheduleRow> items, int page, int size, Long totalCount, String nextCursor, boolean hasMore) {
    /** 기존 페이지 조회 호출을 유지한다. */
    public SchedulePageView(List<ScheduleRow> items, int page, int size, long totalCount) {
        this(items, page, size, totalCount, null, ((long) page + 1) * size < totalCount);
    }
}
