package com.gyote.silvercare.home.api.dto.response;

import com.gyote.silvercare.health_record.api.dto.response.HealthRecordResponseDto;

import java.time.Instant;
import java.util.List;

public record PatientHomeResponseDto(
        Instant asOf,
        HomeAgendaResponseDto agenda,
        String inviteCode,
        List<HealthRecordResponseDto> recentRecords) {}
