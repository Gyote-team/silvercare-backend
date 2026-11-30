package com.gyote.silvercare.home.query.model;

import java.util.List;
import java.util.UUID;

public record HomeAgendaView(
        UUID patientId,
        String name,
        long todayScheduleCount,
        long remainingTodayCount,
        List<HomeScheduleView> upcomingSchedules) {}
