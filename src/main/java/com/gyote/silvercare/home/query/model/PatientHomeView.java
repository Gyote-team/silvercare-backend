package com.gyote.silvercare.home.query.model;

import com.gyote.silvercare.health_record.query.model.HealthRecordView;

import java.time.Instant;
import java.util.List;

public record PatientHomeView(
        Instant asOf,
        HomeAgendaView agenda,
        String inviteCode,
        List<HealthRecordView> recentRecords) {}
