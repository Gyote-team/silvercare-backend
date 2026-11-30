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
}
