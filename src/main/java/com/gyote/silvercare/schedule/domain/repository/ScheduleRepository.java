package com.gyote.silvercare.schedule.domain.repository;

import com.gyote.silvercare.schedule.domain.entity.Schedule;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ScheduleRepository extends JpaRepository<Schedule, UUID> {
    /** 홈에서 허용된 개인들의 예정 상태·미삭제 일정만 한 번에 조회한다. */
    java.util.List<Schedule> findByPatientIdInAndStatusAndDeletedAtIsNull(java.util.Collection<UUID> patientIds, com.gyote.silvercare.schedule.domain.ScheduleStatus status);

    /** 삭제되지 않은 일정 한 건을 반환한다. */
    Optional<Schedule> findByIdAndDeletedAtIsNull(UUID id);

    /** 대상 개인의 삭제되지 않은 반복 규칙을 페이지로 조회한다. */
    Page<Schedule> findByPatientIdAndDeletedAtIsNull(UUID patientId, Pageable pageable);

    /** 기간과 겹칠 수 있는 규칙을 시작일·ID 키셋으로 나누어 읽는다. */
    @org.springframework.data.jpa.repository.Query("select s from Schedule s where s.patientId=:patient and s.deletedAt is null"
            + " and s.startsAt<:end and (s.startsAt>=:start or (s.repeatFrequency<>com.gyote.silvercare.schedule.domain.RepeatFrequency.NONE"
            + " and (s.repeatUntil is null or s.repeatUntil>=:fromDay)))"
            + " and (s.startsAt>:afterTime or (s.startsAt=:afterTime and s.id>:afterId)) order by s.startsAt,s.id")
    java.util.List<Schedule> findPeriodCandidates(
            @org.springframework.data.repository.query.Param("patient") UUID patient,
            @org.springframework.data.repository.query.Param("start") java.time.Instant start,
            @org.springframework.data.repository.query.Param("end") java.time.Instant end,
            @org.springframework.data.repository.query.Param("fromDay") java.time.LocalDate fromDay,
            @org.springframework.data.repository.query.Param("afterTime") java.time.Instant afterTime,
            @org.springframework.data.repository.query.Param("afterId") UUID afterId, Pageable pageable);

    /** 같은 일정의 중복 알림 생성과 일정 변경을 직렬화한다. */
    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from Schedule s where s.id=:id")
    Optional<Schedule> findForNotificationUpdate(
            @org.springframework.data.repository.query.Param("id") UUID id);

    /** 유효한 복약 일정 중 현재 지연 허용 구간과 겹칠 수 있는 행만 안정된 ID 순으로 조회한다. */
    @org.springframework.data.jpa.repository.Query(
            "select s.id from Schedule s where s.deletedAt is null and"
                + " s.status=com.gyote.silvercare.schedule.domain.ScheduleStatus.SCHEDULED and"
                + " s.scheduleType=com.gyote.silvercare.schedule.domain.ScheduleType.MEDICATION and"
                + " s.startsAt<=:now and"
                + " ((s.repeatFrequency=com.gyote.silvercare.schedule.domain.RepeatFrequency.NONE"
                + " and s.startsAt>=:start) or"
                + " (s.repeatFrequency<>com.gyote.silvercare.schedule.domain.RepeatFrequency.NONE"
                + " and (s.repeatUntil is null or s.repeatUntil>=:day))) order by s.id")
    java.util.List<UUID> findMedicationNotificationCandidates(
            @org.springframework.data.repository.query.Param("start") java.time.Instant start,
            @org.springframework.data.repository.query.Param("now") java.time.Instant now,
            @org.springframework.data.repository.query.Param("day") java.time.LocalDate day,
            Pageable page);
}
