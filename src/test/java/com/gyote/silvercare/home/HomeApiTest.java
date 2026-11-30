package com.gyote.silvercare.home;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gyote.silvercare.care_relation.domain.*;
import com.gyote.silvercare.care_relation.domain.repository.CareRelationRepository;
import com.gyote.silvercare.global.auth.application.JwtService;
import com.gyote.silvercare.health_record.domain.entity.HealthRecord;
import com.gyote.silvercare.health_record.domain.repository.HealthRecordRepository;
import com.gyote.silvercare.patient.domain.repository.PatientRepository;
import com.gyote.silvercare.schedule.domain.*;
import com.gyote.silvercare.schedule.domain.entity.Schedule;
import com.gyote.silvercare.schedule.domain.repository.ScheduleRepository;
import com.gyote.silvercare.user.command.application.UserAccountService;
import com.gyote.silvercare.user.domain.*;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.*;
import java.util.*;

@SpringBootTest(
        properties = "spring.datasource.url=jdbc:h2:mem:home-api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class HomeApiTest {
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired UserAccountService accounts;
    @Autowired PatientRepository patients;
    @Autowired CareRelationRepository relations;
    @Autowired ScheduleRepository schedules;
    @Autowired HealthRecordRepository records;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    User person, caregiver, other;
    UUID patient;
    LocalDate today;

    @BeforeEach
    void setup() {
        person = user(UserRole.PATIENT);
        caregiver = user(UserRole.CAREGIVER);
        other = user(UserRole.PATIENT);
        patient = patients.findByUserId(person.getId()).orElseThrow().getId();
        today = LocalDate.now(ZoneId.of("Asia/Seoul"));
    }

    User user(UserRole role) {
        String id = "home-" + UUID.randomUUID();
        accounts.loginOrRegister(id, "가상 이용자");
        return accounts.chooseRole(id, role);
    }

    String getHome(User u, String role) throws Exception {
        return mvc.perform(
                        get("/api/home/" + role).header("Authorization", "Bearer " + jwt.create(u)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    void link(UUID id, CareRelationStatus status) {
        var r = new CareRelation();
        r.setPatientId(id);
        r.setCaregiverId(caregiver.getId());
        r.setStatus(status);
        relations.saveAndFlush(r);
    }

    Schedule schedule(String name, Instant start, RepeatFrequency repeat, LocalDate until) {
        return schedules.saveAndFlush(
                Schedule.create(
                        patient,
                        null,
                        0,
                        new ScheduleInput(
                                name, ScheduleType.MEDICATION, start, null, repeat, 1, until),
                        person.getId()));
    }

    Instant at(LocalDate day, int hour) {
        return day.atTime(hour, 0).atZone(ZoneId.of("Asia/Seoul")).toInstant();
    }

    @Test
    void personalWithoutCaregiverHasInviteAndEmptyData() throws Exception {
        var before = patients.findById(patient).orElseThrow().getInviteCode();
        var result = json.readTree(getHome(person, "patient"));
        assertThat(result.path("agenda").path("patientId").asText()).isEqualTo(patient.toString());
        assertThat(result.path("inviteCode").asText()).isEqualTo(before);
        assertThat(result.path("recentRecords").size()).isZero();
        assertThat(result.path("agenda").path("upcomingSchedules").size()).isZero();
        assertThat(patients.findById(patient).orElseThrow().getInviteCode()).isEqualTo(before);
    }

    @Test
    void wrongRoleAndUnauthenticatedAreRejected() throws Exception {
        mvc.perform(get("/api/home/patient")).andExpect(status().isUnauthorized());
        mvc.perform(
                        get("/api/home/patient")
                                .header("Authorization", "Bearer " + jwt.create(caregiver)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("HOME_001"));
        mvc.perform(
                        get("/api/home/caregiver")
                                .header("Authorization", "Bearer " + jwt.create(person)))
                .andExpect(status().isForbidden());
    }

    @Test
    void caregiverOnlySeesActiveNotRequestedRevokedOrWithdrawn() throws Exception {
        link(patient, CareRelationStatus.ACTIVE);
        var second = patients.findByUserId(other.getId()).orElseThrow();
        link(second.getId(), CareRelationStatus.REQUESTED);
        var revoked = user(UserRole.PATIENT);
        link(
                patients.findByUserId(revoked.getId()).orElseThrow().getId(),
                CareRelationStatus.REVOKED);
        var withdrawn = user(UserRole.PATIENT);
        link(
                patients.findByUserId(withdrawn.getId()).orElseThrow().getId(),
                CareRelationStatus.ACTIVE);
        db.update(
                "update users set status='WITHDRAWN',deleted_at=CURRENT_TIMESTAMP where id=?",
                withdrawn.getId());
        var result = json.readTree(getHome(caregiver, "caregiver"));
        assertThat(result.path("patients").size()).isEqualTo(1);
        assertThat(result.path("patients").get(0).path("patientId").asText())
                .isEqualTo(patient.toString());
        assertThat(result.has("inviteCode")).isFalse();
        assertThat(result.has("recentRecords")).isFalse();
        assertThat(result.path("connectionRequired").asBoolean()).isFalse();
    }

    @Test
    void caregiverWithNoActiveConnectionsGetsGuidance() throws Exception {
        var result = json.readTree(getHome(caregiver, "caregiver"));
        assertThat(result.path("connectionRequired").asBoolean()).isTrue();
        assertThat(result.path("patients").size()).isZero();
    }

    @Test
    void recordsAreLimitedOrderedByRecordedTimeAndScopedWithoutDeletedRows() throws Exception {
        for (int i = 0; i < 5; i++) {
            var r =
                    records.saveAndFlush(
                            HealthRecord.create(patient, person.getId(), null, "기록" + i, false));
            db.update(
                    "update health_records set recorded_at=? where id=?",
                    java.sql.Timestamp.from(Instant.parse("2026-11-01T00:00:00Z").plusSeconds(i)),
                    r.getId());
        }
        var removed = HealthRecord.create(patient, person.getId(), null, "삭제 기록", false);
        removed.delete();
        records.saveAndFlush(removed);
        records.saveAndFlush(
                HealthRecord.create(
                        patients.findByUserId(other.getId()).orElseThrow().getId(),
                        other.getId(),
                        null,
                        "다른 개인 기록",
                        false));
        var result = json.readTree(getHome(person, "patient")).path("recentRecords");
        assertThat(result.size()).isEqualTo(3);
        assertThat(result.get(0).path("body").asText()).isEqualTo("기록4");
        assertThat(result.toString()).doesNotContain("삭제 기록", "다른 개인 기록");
    }

    @Test
    void recurringTodayCountsIncludePastSlotsButUpcomingExcludesPastCompletedDeletedAndExpired()
            throws Exception {
        schedule("오늘 아침", at(today, 0), RepeatFrequency.NONE, null);
        schedule("내일 일정", at(today.plusDays(1), 12), RepeatFrequency.NONE, null);
        schedule("어제 시작 반복", at(today.minusDays(1), 23), RepeatFrequency.DAILY, today.plusDays(3));
        schedule("종료일 포함", at(today.minusDays(1), 20), RepeatFrequency.DAILY, today);
        schedule("반복 만료", at(today.minusDays(3), 12), RepeatFrequency.DAILY, today.minusDays(1));
        var removed = schedule("삭제 일정", at(today, 12), RepeatFrequency.NONE, null);
        removed.delete(person.getId());
        schedules.saveAndFlush(removed);
        var done = schedule("완료 일정", at(today, 12), RepeatFrequency.NONE, null);
        db.update("update schedules set status='COMPLETED' where id=?", done.getId());
        var foreign =
                Schedule.create(
                        patients.findByUserId(other.getId()).orElseThrow().getId(),
                        null,
                        0,
                        new ScheduleInput(
                                "다른 개인 일정",
                                ScheduleType.TEST,
                                at(today, 12),
                                null,
                                RepeatFrequency.NONE,
                                1,
                                null),
                        other.getId());
        schedules.saveAndFlush(foreign);
        link(patient, CareRelationStatus.ACTIVE);
        var agenda = json.readTree(getHome(person, "patient")).path("agenda");
        assertThat(agenda.path("todayScheduleCount").asLong()).isEqualTo(3);
        assertThat(agenda.path("upcomingSchedules").size()).isLessThanOrEqualTo(3);
        assertThat(agenda.path("upcomingSchedules").toString())
                .doesNotContain("삭제 일정", "완료 일정", "반복 만료", "다른 개인 일정", "오늘 아침");
        var care = json.readTree(getHome(caregiver, "caregiver")).path("patients").get(0);
        assertThat(care.path("todayScheduleCount").asLong()).isEqualTo(3);
    }

    @Test
    void personCannotSelectAnotherPatientUsingQueryParameter() throws Exception {
        var second = patients.findByUserId(other.getId()).orElseThrow().getId();
        mvc.perform(
                        get("/api/home/patient")
                                .param("patientId", second.toString())
                                .header("Authorization", "Bearer " + jwt.create(person)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agenda.patientId").value(patient.toString()));
    }

    @Test
    void koreanDayBoundaryAndWeeklyInclusiveEndAreCounted() throws Exception {
        schedule("오늘 시작", at(today, 0), RepeatFrequency.NONE, null);
        schedule("내일 시작", at(today.plusDays(1), 0), RepeatFrequency.NONE, null);
        schedule("지난 단일 일정", at(today.minusDays(1), 23), RepeatFrequency.NONE, null);
        schedule("매주 종료일 포함", at(today.minusDays(7), 12), RepeatFrequency.WEEKLY, today);
        schedule("매주 종료됨", at(today.minusDays(7), 12), RepeatFrequency.WEEKLY, today.minusDays(1));
        var canceled = schedule("취소만 된 일정", at(today, 12), RepeatFrequency.NONE, null);
        db.update("update schedules set status='CANCELLED' where id=?", canceled.getId());
        long before = schedules.count();
        var result = json.readTree(getHome(person, "patient")).path("agenda");
        assertThat(result.path("todayScheduleCount").asLong()).isEqualTo(2);
        assertThat(result.path("upcomingSchedules").toString())
                .doesNotContain("지난 단일 일정", "매주 종료됨", "취소만 된 일정");
        assertThat(schedules.count()).isEqualTo(before);
        assertThat(schedules.findById(canceled.getId()).orElseThrow().getVersion()).isZero();
    }
}
