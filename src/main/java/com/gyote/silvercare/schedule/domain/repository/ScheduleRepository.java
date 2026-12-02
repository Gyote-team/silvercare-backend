package com.gyote.silvercare.schedule.domain.repository;

import com.gyote.silvercare.schedule.domain.entity.Schedule;
import com.gyote.silvercare.schedule.domain.ScheduleStatus;
import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;
import java.util.List;
import java.util.Collection;
import java.time.Instant;
import java.time.LocalDate;

public interface ScheduleRepository extends JpaRepository<Schedule, UUID> {
    /** 홈에서 허용된 개인들의 예정 상태·미삭제 일정만 한 번에 조회한다. */
    List<Schedule> findByPatientIdInAndStatusAndDeletedAtIsNull(
            Collection<UUID> patientIds, ScheduleStatus status);

    /** 삭제되지 않은 일정 한 건을 반환한다. */
    Optional<Schedule> findByIdAndDeletedAtIsNull(UUID id);

    /** 대상 개인의 삭제되지 않은 반복 규칙을 페이지로 조회한다. */
    Page<Schedule> findByPatientIdAndDeletedAtIsNull(UUID patientId, Pageable pageable);

    /** 기간과 겹칠 수 있는 규칙을 시작일·ID 키셋으로 나누어 읽는다. */
    @Query("select s from Schedule s where s.patientId=:patient and s.deletedAt is null"
            + " and (:period=false or (s.startsAt<:end and (s.startsAt>=:start or (s.repeatFrequency<>com.gyote.silvercare.schedule.domain.RepeatFrequency.NONE"
            + " and (s.repeatUntil is null or s.repeatUntil>=:fromDay)))))"
            + " and (:hasCursor=false or s.startsAt>:afterTime or (s.startsAt=:afterTime and s.id>:afterId)) order by s.startsAt,s.id")
    List<Schedule> findPeriodCandidates(
            @Param("patient") UUID patient,
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("fromDay") LocalDate fromDay,
            @Param("afterTime") Instant afterTime,
            @Param("afterId") UUID afterId,
            @Param("period") boolean period,
            @Param("hasCursor") boolean hasCursor,
            Pageable pageable);

    /** 같은 일정의 중복 알림 생성과 일정 변경을 직렬화한다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Schedule s where s.id=:id")
    Optional<Schedule> findForNotificationUpdate(
            @Param("id") UUID id);

    /** 유효한 복약 일정 중 현재 지연 허용 구간과 겹칠 수 있는 행만 안정된 ID 순으로 조회한다. */
    @Query(
            "select s.id from Schedule s where s.deletedAt is null and"
                + " s.status=com.gyote.silvercare.schedule.domain.ScheduleStatus.SCHEDULED and"
                + " s.scheduleType=com.gyote.silvercare.schedule.domain.ScheduleType.MEDICATION and"
                + " s.notificationEnabled=true and s.startsAt<=:now and"
                + " ((s.repeatFrequency=com.gyote.silvercare.schedule.domain.RepeatFrequency.NONE"
                + " and s.startsAt>=:start) or"
                + " (s.repeatFrequency<>com.gyote.silvercare.schedule.domain.RepeatFrequency.NONE"
                + " and (s.repeatUntil is null or s.repeatUntil>=:day))) order by s.id")
    List<UUID> findMedicationNotificationCandidates(
            @Param("start") Instant start,
            @Param("now") Instant now,
            @Param("day") LocalDate day,
            Pageable page);
}
