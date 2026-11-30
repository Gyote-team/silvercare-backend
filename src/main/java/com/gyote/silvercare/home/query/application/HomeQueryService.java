package com.gyote.silvercare.home.query.application;

import com.gyote.silvercare.care_relation.domain.CareRelation;
import com.gyote.silvercare.care_relation.domain.CareRelationStatus;
import com.gyote.silvercare.care_relation.domain.repository.CareRelationRepository;
import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.health_record.domain.repository.HealthRecordRepository;
import com.gyote.silvercare.health_record.query.application.HealthRecordQueryService;
import com.gyote.silvercare.home.error.HomeErrorCode;
import com.gyote.silvercare.home.query.model.*;
import com.gyote.silvercare.patient.domain.Patient;
import com.gyote.silvercare.patient.domain.repository.PatientRepository;
import com.gyote.silvercare.schedule.domain.ScheduleStatus;
import com.gyote.silvercare.schedule.domain.entity.Schedule;
import com.gyote.silvercare.schedule.domain.repository.ScheduleRepository;
import com.gyote.silvercare.schedule.query.application.ScheduleQueryService;
import com.gyote.silvercare.user.domain.*;
import com.gyote.silvercare.user.domain.repository.UserRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class HomeQueryService {
    private final PatientRepository patients;
    private final CareRelationRepository relations;
    private final UserRepository users;
    private final ScheduleRepository schedules;
    private final HealthRecordRepository records;

    public HomeQueryService(
            PatientRepository patients,
            CareRelationRepository relations,
            UserRepository users,
            ScheduleRepository schedules,
            HealthRecordRepository records) {
        this.patients = patients;
        this.relations = relations;
        this.users = users;
        this.schedules = schedules;
        this.records = records;
    }

    /** 본인의 최근 기록·다가오는 일정·초대 코드를 변경 없이 반환한다. */
    public PatientHomeView patient(User actor) {
        requireRole(actor, UserRole.PATIENT);
        var patient =
                patients.findByUserId(actor.getId())
                        .orElseThrow(() -> new BusinessException(HomeErrorCode.ACCESS_DENIED));
        Instant now = Instant.now();
        var rows = records.findRecentForHome(patient.getId(), PageRequest.of(0, 3));
        var authors =
                users
                        .findAllById(
                                rows.stream().map(r -> r.getAuthorUserId()).distinct().toList())
                        .stream()
                        .collect(Collectors.toMap(User::getId, User::getName));
        return new PatientHomeView(
                now,
                agendas(List.of(patient), Map.of(actor.getId(), actor), now).get(0),
                patient.getInviteCode(),
                rows.stream()
                        .map(
                                r ->
                                        HealthRecordQueryService.view(
                                                r,
                                                authors.getOrDefault(r.getAuthorUserId(), "이용자")))
                        .toList());
    }

    /** ACTIVE 연결과 활성 개인만 포함해 개인별 오늘 일정 수와 다음 일정을 반환한다. */
    public CaregiverHomeView caregiver(User actor) {
        requireRole(actor, UserRole.CAREGIVER);
        Instant now = Instant.now();
        var ids =
                relations
                        .findByCaregiverIdAndStatus(actor.getId(), CareRelationStatus.ACTIVE)
                        .stream()
                        .map(CareRelation::getPatientId)
                        .distinct()
                        .toList();
        var profiles = patients.findAllById(ids);
        var owners =
                users
                        .findAllById(profiles.stream().map(Patient::getUserId).distinct().toList())
                        .stream()
                        .filter(u -> u.getStatus() == UserStatus.ACTIVE && u.getDeletedAt() == null)
                        .collect(Collectors.toMap(User::getId, Function.identity()));
        var allowed =
                profiles.stream()
                        .filter(p -> owners.containsKey(p.getUserId()))
                        .sorted(
                                Comparator.comparing(
                                                (Patient p) -> owners.get(p.getUserId()).getName())
                                        .thenComparing(Patient::getId))
                        .toList();
        var result = agendas(allowed, owners, now);
        return new CaregiverHomeView(now, result, result.isEmpty());
    }

    private List<HomeAgendaView> agendas(
            List<Patient> profiles, Map<UUID, User> owners, Instant now) {
        if (profiles.isEmpty()) return List.of();
        var grouped =
                schedules
                        .findByPatientIdInAndStatusAndDeletedAtIsNull(
                                profiles.stream().map(Patient::getId).toList(),
                                ScheduleStatus.SCHEDULED)
                        .stream()
                        .collect(Collectors.groupingBy(Schedule::getPatientId));
        var day = now.atZone(ZoneId.of("Asia/Seoul")).toLocalDate();
        var start = day.atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant();
        var end = day.plusDays(1).atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant();
        return profiles.stream()
                .map(
                        p -> {
                            var rows = grouped.getOrDefault(p.getId(), List.of());
                            long today =
                                    rows.stream()
                                            .map(s -> ScheduleQueryService.nextOccurrence(s, start))
                                            .filter(
                                                    t ->
                                                            t != null
                                                                    && !t.isBefore(start)
                                                                    && t.isBefore(end))
                                            .count();
                            var upcoming =
                                    rows.stream()
                                            .map(
                                                    s ->
                                                            new HomeScheduleView(
                                                                    s.getId(),
                                                                    s.getTitle(),
                                                                    s.getScheduleType(),
                                                                    ScheduleQueryService
                                                                            .nextOccurrence(
                                                                                    s, now)))
                                            .filter(
                                                    s ->
                                                            s.nextOccurrenceAt() != null
                                                                    && !s.nextOccurrenceAt()
                                                                            .isBefore(now))
                                            .sorted(
                                                    Comparator.comparing(
                                                                    HomeScheduleView
                                                                            ::nextOccurrenceAt)
                                                            .thenComparing(
                                                                    HomeScheduleView::scheduleId))
                                            .toList();
                            long remaining =
                                    upcoming.stream()
                                            .filter(s -> s.nextOccurrenceAt().isBefore(end))
                                            .count();
                            return new HomeAgendaView(
                                    p.getId(),
                                    owners.get(p.getUserId()).getName(),
                                    today,
                                    remaining,
                                    upcoming.stream().limit(3).toList());
                        })
                .toList();
    }

    private void requireRole(User actor, UserRole role) {
        if (actor == null
                || actor.getStatus() != UserStatus.ACTIVE
                || actor.getDeletedAt() != null
                || actor.getRole() != role)
            throw new BusinessException(HomeErrorCode.ACCESS_DENIED);
    }
}
