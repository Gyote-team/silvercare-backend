package com.gyote.silvercare.home.api.mapper;

import com.gyote.silvercare.health_record.api.mapper.HealthRecordResponseMapper;
import com.gyote.silvercare.home.api.dto.response.*;
import com.gyote.silvercare.home.query.model.*;

import org.springframework.stereotype.Component;

@Component
public class HomeResponseMapper {
    private final HealthRecordResponseMapper records;

    public HomeResponseMapper(HealthRecordResponseMapper records) {
        this.records = records;
    }

    /** 개인 홈 조회 모델을 HTTP 응답으로 바꾼다. */
    public PatientHomeResponseDto toResponse(PatientHomeView v) {
        return new PatientHomeResponseDto(
                v.asOf(),
                agenda(v.agenda()),
                v.inviteCode(),
                v.recentRecords().stream().map(records::toResponse).toList());
    }

    /** 보호자 홈 조회 모델을 HTTP 응답으로 바꾼다. */
    public CaregiverHomeResponseDto toResponse(CaregiverHomeView v) {
        return new CaregiverHomeResponseDto(
                v.asOf(), v.patients().stream().map(this::agenda).toList(), v.connectionRequired());
    }

    private HomeAgendaResponseDto agenda(HomeAgendaView v) {
        return new HomeAgendaResponseDto(
                v.patientId(),
                v.name(),
                v.todayScheduleCount(),
                v.remainingTodayCount(),
                v.upcomingSchedules().stream()
                        .map(
                                s ->
                                        new HomeAgendaResponseDto.SchedulePreviewResponseDto(
                                                s.scheduleId(),
                                                s.title(),
                                                s.scheduleType(),
                                                s.nextOccurrenceAt()))
                        .toList());
    }
}
