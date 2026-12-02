package com.gyote.silvercare.notification;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gyote.silvercare.care_relation.domain.*;
import com.gyote.silvercare.care_relation.domain.repository.CareRelationRepository;
import com.gyote.silvercare.global.auth.application.JwtService;
import com.gyote.silvercare.notification.command.application.*;
import com.gyote.silvercare.notification.domain.entity.*;
import com.gyote.silvercare.notification.domain.repository.*;
import com.gyote.silvercare.notification.infrastructure.WebPushGateway;
import com.gyote.silvercare.patient.domain.repository.PatientRepository;
import com.gyote.silvercare.schedule.domain.*;
import com.gyote.silvercare.schedule.domain.entity.Schedule;
import com.gyote.silvercare.schedule.domain.repository.ScheduleRepository;
import com.gyote.silvercare.user.command.application.UserAccountService;
import com.gyote.silvercare.user.domain.*;
import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:medication-api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
            "silvercare.medication.internal-token=unit-internal-token"
        })
@AutoConfigureMockMvc
class MedicationNotificationApiTest {
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired UserAccountService accounts;
    @Autowired PatientRepository patients;
    @Autowired CareRelationRepository relations;
    @Autowired ScheduleRepository schedules;
    @Autowired MedicationNotificationRepository deliveries;
    @Autowired SystemNotificationRepository notices;
    @Autowired WebPushSubscriptionRepository subscriptions;
    @Autowired MedicationReminderCommandService commands;
    @Autowired WebPushSubscriptionCommandService pushCommands;
    @Autowired com.gyote.silvercare.user.domain.repository.UserRepository users;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired EntityManager entityManager;
    @Autowired PlatformTransactionManager transactionManager;
    @MockBean WebPushGateway push;
    User person, care, outsider;
    UUID patient;
    Instant now;

    @BeforeEach
    void setup() {
        person = user(UserRole.PATIENT);
        care = user(UserRole.CAREGIVER);
        outsider = user(UserRole.CAREGIVER);
        patient = patients.findByUserId(person.getId()).orElseThrow().getId();
        now = Instant.now();
    }

    @ParameterizedTest
    @EnumSource(
            value = RepeatFrequency.class,
            names = {"DAILY", "WEEKLY"})
    void legacyRepeatWithoutEndIsScannedAndNotifiedOnce(RepeatFrequency frequency)
            throws Exception {
        var start = now.minusSeconds(30).atZone(ZoneId.of("Asia/Seoul"));
        var previous =
                frequency == RepeatFrequency.WEEKLY ? start.minusWeeks(1) : start.minusDays(1);
        var schedule =
                schedule(
                        ScheduleType.MEDICATION,
                        previous.toInstant(),
                        frequency,
                        start.toLocalDate().plusDays(30));
        // 현재 등록 API·DB 제약은 종료일 필수다. 이전 데이터의 null을 H2에서 재현해 조회 경로를 방어한다.
        db.update("update schedules set repeat_until=null where id=?", schedule.getId());
        var candidates =
                schedules.findMedicationNotificationCandidates(
                        now.minusSeconds(300),
                        now,
                        now.minusSeconds(300).atZone(ZoneId.of("Asia/Seoul")).toLocalDate(),
                        org.springframework.data.domain.PageRequest.of(0, 10000));
        assertThat(candidates).contains(schedule.getId());
        assertThat(commands.generate(schedule.getId(), now)).isEqualTo(1);
        assertThat(commands.generate(schedule.getId(), now)).isZero();
        assertThat(list(person).path("unreadCount").asInt()).isEqualTo(1);
    }

    @Test
    void disabledScheduleIsSkippedAndOldClientUpdatesPreserveItsPreference() throws Exception {
        var s = due();
        updatePreference(s, false);
        assertThat(commands.generate(s.getId(), now)).isZero();
        assertThat(schedules.findMedicationNotificationCandidates(now.minusSeconds(300), now,
                now.atZone(ZoneId.of("Asia/Seoul")).toLocalDate(),
                org.springframework.data.domain.PageRequest.of(0, 10000))).doesNotContain(s.getId());
        var disabled = schedules.findById(s.getId()).orElseThrow();
        updatePreference(disabled, null);
        assertThat(schedules.findById(s.getId()).orElseThrow().isNotificationEnabled()).isFalse();
        mvc.perform(get("/api/schedules/" + s.getId()).header("Authorization", token(person)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.notificationEnabled").value(false));
        updatePreference(schedules.findById(s.getId()).orElseThrow(), true);
        assertThat(commands.generate(s.getId(), now)).isEqualTo(1);
    }

    @Test
    void turningOffCancelsQueuedPushAndTurningBackOnDoesNotReviveIt() throws Exception {
        when(push.enabled()).thenReturn(true);
        subscribe(person, "schedule-setting");
        var s = due();
        commands.generate(s.getId(), now);
        var pending = deliveries.findPushPending(org.springframework.data.domain.PageRequest.of(0, 1000))
                .stream().map(deliveries::findById).map(Optional::orElseThrow)
                .filter(d -> d.getScheduleId().equals(s.getId())).findFirst().orElseThrow();
        updatePreference(s, false);
        assertThat(deliveries.findById(pending.getId()).orElseThrow().getStatus()).isEqualTo("CANCELLED");
        updatePreference(schedules.findById(s.getId()).orElseThrow(), true);
        commands.send(pending.getId());
        verify(push, never()).send(any(), any(), any());
        assertThat(list(person).path("items").size()).isEqualTo(1);
    }

    @Test
    void changingOnlyMedicationTypeCancelsPendingPushWithPreferenceOmitted() throws Exception {
        when(push.enabled()).thenReturn(true);
        subscribe(person, "type-change");
        var schedule = due();
        commands.generate(schedule.getId(), now);
        var queued = deliveries.findPushPending(org.springframework.data.domain.PageRequest.of(0, 1000))
                .stream().map(deliveries::findById).map(Optional::orElseThrow)
                .filter(row -> row.getScheduleId().equals(schedule.getId())).findFirst().orElseThrow();
        var body = preferenceBody(schedule, null);
        body.put("scheduleType", "PERSONAL");
        mvc.perform(put("/api/schedules/" + schedule.getId()).header("Authorization", token(person))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduleType").value("PERSONAL"))
                .andExpect(jsonPath("$.notificationEnabled").value(false));
        assertThat(deliveries.findById(queued.getId()).orElseThrow().getStatus()).isEqualTo("CANCELLED");
        commands.send(queued.getId());
        verify(push, never()).send(any(), any(), any());
    }

    @Test
    void bulkCancellationClearsStaleEntitiesAndFlushesScheduleChangesFirst() {
        when(push.enabled()).thenReturn(true);
        subscribe(person, "context-clear");
        var schedule = due();
        commands.generate(schedule.getId(), now);
        var queuedId = deliveries.findPushPending(org.springframework.data.domain.PageRequest.of(0, 1000))
                .stream().filter(id -> deliveries.findById(id).orElseThrow().getScheduleId().equals(schedule.getId()))
                .findFirst().orElseThrow();
        new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
            var managedSchedule = schedules.findById(schedule.getId()).orElseThrow();
            var managedDelivery = deliveries.findById(queuedId).orElseThrow();
            assertThat(entityManager.contains(managedDelivery)).isTrue();
            managedSchedule.update(new ScheduleInput("변경 보존 확인", ScheduleType.MEDICATION,
                    managedSchedule.getStartsAt(), null, RepeatFrequency.NONE, 1, null, false),
                    ScheduleStatus.SCHEDULED, person.getId());
            deliveries.cancelPendingForSchedule(schedule.getId());
            assertThat(entityManager.contains(managedDelivery)).isFalse();
            assertThat(deliveries.findById(queuedId).orElseThrow().getStatus()).isEqualTo("CANCELLED");
            assertThat(schedules.findById(schedule.getId()).orElseThrow().getTitle()).isEqualTo("변경 보존 확인");
        });
        assertThat(schedules.findById(schedule.getId()).orElseThrow().isNotificationEnabled()).isFalse();
    }

    @Test
    void oldCreatesKeepMedicationDefaultAndOtherTypesCannotEnableMedicationReminders() throws Exception {
        var s = due();
        var body = preferenceBody(s, null);
        body.remove("version");
        mvc.perform(post("/api/schedules").header("Authorization", token(person))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.notificationEnabled").value(true));
        body.put("scheduleType", "PERSONAL");
        body.put("notificationEnabled", true);
        mvc.perform(post("/api/schedules").header("Authorization", token(person))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/schedules/" + s.getId()).header("Authorization", token(outsider))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(preferenceBody(s, false))))
                .andExpect(status().isForbidden());
    }

    private Map<String, Object> preferenceBody(Schedule s, Boolean enabled) {
        var body = new HashMap<String, Object>();
        body.put("title", s.getTitle()); body.put("scheduleType", s.getScheduleType());
        body.put("startsAt", s.getStartsAt().toString()); body.put("repeatFrequency", s.getRepeatFrequency());
        body.put("repeatInterval", s.getRepeatInterval()); body.put("repeatUntil", s.getRepeatUntil());
        body.put("status", "SCHEDULED"); body.put("version", s.getVersion());
        if (enabled != null) body.put("notificationEnabled", enabled);
        return body;
    }

    private void updatePreference(Schedule s, Boolean enabled) throws Exception {
        mvc.perform(put("/api/schedules/" + s.getId()).header("Authorization", token(person))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(preferenceBody(s, enabled))))
                .andExpect(status().isOk());
    }

    User user(UserRole role) {
        String id = "med-test-" + UUID.randomUUID();
        accounts.loginOrRegister(id, "가상 이용자");
        return accounts.chooseRole(id, role);
    }

    CareRelation link(User caregiver, CareRelationStatus status) {
        var r = new CareRelation();
        r.setPatientId(patient);
        r.setCaregiverId(caregiver.getId());
        r.setStatus(status);
        return relations.saveAndFlush(r);
    }

    Schedule schedule(ScheduleType type, Instant start, RepeatFrequency repeat, LocalDate until) {
        return schedules.saveAndFlush(
                Schedule.create(
                        patient,
                        null,
                        0,
                        new ScheduleInput("가상 복약", type, start, null, repeat, 1, until),
                        person.getId()));
    }

    Schedule due() {
        return schedule(ScheduleType.MEDICATION, now.minusSeconds(30), RepeatFrequency.NONE, null);
    }

    String token(User u) {
        return "Bearer " + jwt.create(u);
    }

    com.fasterxml.jackson.databind.JsonNode list(User u) throws Exception {
        return json.readTree(
                mvc.perform(get("/api/notifications").header("Authorization", token(u)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    WebPushSubscription subscribe(User u, String suffix) {
        byte[] key = new byte[65];
        key[0] = 4;
        var s =
                WebPushSubscription.create(
                        u.getId(),
                        suffix.repeat(64).substring(0, 64),
                        "https://fcm.googleapis.com/fcm/send/" + suffix,
                        Base64.getUrlEncoder().withoutPadding().encodeToString(key),
                        Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]));
        return subscriptions.saveAndFlush(s);
    }

    @Test
    void personalAndActiveCaregiverReceiveOnceRequestedUserDoesNot() throws Exception {
        link(care, CareRelationStatus.ACTIVE);
        link(outsider, CareRelationStatus.REQUESTED);
        var s = due();
        assertThat(commands.generate(s.getId(), now)).isEqualTo(2);
        assertThat(commands.generate(s.getId(), now)).isZero();
        assertThat(list(person).path("unreadCount").asInt()).isEqualTo(1);
        assertThat(list(care).path("items").get(0).path("type").asText())
                .isEqualTo("MEDICATION_DUE");
        assertThat(list(outsider).path("items").size()).isZero();
        String id = list(person).path("items").get(0).path("id").asText();
        mvc.perform(
                        patch("/api/notifications/" + id + "/read")
                                .header("Authorization", token(person)))
                .andExpect(status().isNoContent());
        mvc.perform(
                        patch("/api/notifications/" + id + "/read")
                                .header("Authorization", token(person)))
                .andExpect(status().isNoContent());
        assertThat(list(person).path("unreadCount").asInt()).isZero();
        mvc.perform(
                        patch("/api/notifications/" + id + "/read")
                                .header("Authorization", token(care)))
                .andExpect(status().isNotFound());
    }

    @Test
    void revokedCaregiverCannotReadOldNotificationsOrReceiveNew() throws Exception {
        var r = link(care, CareRelationStatus.ACTIVE);
        var s = due();
        commands.generate(s.getId(), now);
        String id = list(care).path("items").get(0).path("id").asText();
        r.revoke(now);
        relations.saveAndFlush(r);
        assertThat(list(care).path("items").size()).isZero();
        assertThat(list(care).path("unreadCount").asInt()).isZero();
        mvc.perform(
                        patch("/api/notifications/" + id + "/read")
                                .header("Authorization", token(care)))
                .andExpect(status().isNotFound());
        assertThat(commands.generate(due().getId(), now)).isEqualTo(1);
    }

    @Test
    void otherRoleAccountDoesNotShareMedicationNotices() throws Exception {
        commands.generate(due().getId(), now);
        var linked = User.linkedAccount(person, "가상 보호자", UserRole.CAREGIVER);
        users.saveAndFlush(linked);
        // 서로 다른 역할 계정의 수신자 ID는 공유하지 않는다.
        assertThat(list(linked).path("items").size()).isZero();
    }

    @Test
    void futureOldCompletedCanceledDeletedAndNonMedicationAreExcluded() {
        assertThat(
                        commands.generate(
                                schedule(
                                                ScheduleType.MEDICATION,
                                                now.plusSeconds(30),
                                                RepeatFrequency.NONE,
                                                null)
                                        .getId(),
                                now))
                .isZero();
        assertThat(
                        commands.generate(
                                schedule(
                                                ScheduleType.MEDICATION,
                                                now.minusSeconds(301),
                                                RepeatFrequency.NONE,
                                                null)
                                        .getId(),
                                now))
                .isZero();
        assertThat(
                        commands.generate(
                                schedule(
                                                ScheduleType.TEST,
                                                now.minusSeconds(30),
                                                RepeatFrequency.NONE,
                                                null)
                                        .getId(),
                                now))
                .isZero();
        var removed = due();
        removed.delete(person.getId());
        schedules.saveAndFlush(removed);
        assertThat(commands.generate(removed.getId(), now)).isZero();
        var done = due();
        db.update("update schedules set status='COMPLETED' where id=?", done.getId());
        assertThat(commands.generate(done.getId(), now)).isZero();
        var canceled = due();
        db.update("update schedules set status='CANCELLED' where id=?", canceled.getId());
        assertThat(commands.generate(canceled.getId(), now)).isZero();
    }

    @Test
    void repeatingRuleEmitsEachDayOnceAndIncludesKoreanEndDate() {
        var start = now.minusSeconds(30).atZone(ZoneId.of("Asia/Seoul"));
        var end = start.toLocalDate().plusDays(1);
        var s =
                schedule(
                        ScheduleType.MEDICATION,
                        start.minusDays(1).toInstant(),
                        RepeatFrequency.DAILY,
                        end);
        assertThat(commands.generate(s.getId(), now)).isEqualTo(1);
        assertThat(commands.generate(s.getId(), now)).isZero();
        assertThat(commands.generate(s.getId(), start.plusDays(1).toInstant().plusSeconds(10)))
                .isEqualTo(1);
        assertThat(commands.generate(s.getId(), start.plusDays(2).toInstant())).isZero();
    }

    @Test
    void concurrentGenerationCreatesOnlyOneDelivery() throws Exception {
        var s = due();
        var pool = Executors.newFixedThreadPool(4);
        try {
            var gate = new CountDownLatch(1);
            var tasks = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 4; i++)
                tasks.add(
                        pool.submit(
                                () -> {
                                    gate.await();
                                    return commands.generate(s.getId(), now);
                                }));
            gate.countDown();
            int total = 0;
            for (var result : tasks) total += result.get(15, TimeUnit.SECONDS);
            assertThat(total).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void internalEndpointRequiresSeparateTokenAndOrdinaryJwtIsInsufficient() throws Exception {
        mvc.perform(post("/internal/notifications/medication"))
                .andExpect(status().isUnauthorized());
        mvc.perform(
                        post("/internal/notifications/medication")
                                .header("Authorization", token(person)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/internal/notifications/medication").header("X-Internal-Token", "wrong"))
                .andExpect(status().isUnauthorized());
        mvc.perform(
                        post("/internal/notifications/medication")
                                .header("X-Internal-Token", "unit-internal-token"))
                .andExpect(status().isOk());
    }

    @Test
    void pushFailureDoesNotRollbackInAppAndExpiredSubscriptionIsDisabled() throws Exception {
        when(push.enabled()).thenReturn(true);
        when(push.send(any(), any(), any())).thenReturn(410);
        var sub = subscribe(person, "a");
        commands.generate(due().getId(), now);
        var pending =
                deliveries.findPushPending(org.springframework.data.domain.PageRequest.of(0, 100));
        var own =
                pending.stream()
                        .map(deliveries::findById)
                        .map(Optional::orElseThrow)
                        .filter(d -> d.getRecipientUserId().equals(person.getId()))
                        .findFirst()
                        .orElseThrow();
        commands.send(own.getId());
        commands.send(own.getId());
        verify(push, times(1)).send(any(), any(), any());
        assertThat(deliveries.findById(own.getId()).orElseThrow().getStatus()).isEqualTo("FAILED");
        assertThat(subscriptions.findById(sub.getId()).orElseThrow().isActive()).isFalse();
        assertThat(list(person).path("items").size()).isEqualTo(1);
    }

    @Test
    void queuedPushRechecksConnectionAndScheduleBeforeSending() throws Exception {
        when(push.enabled()).thenReturn(true);
        var relation = link(care, CareRelationStatus.ACTIVE);
        subscribe(care, "b");
        var s = due();
        commands.generate(s.getId(), now);
        var pending =
                deliveries.findPushPending(org.springframework.data.domain.PageRequest.of(0, 100));
        relation.revoke(now);
        relations.saveAndFlush(relation);
        for (var id : pending)
            if (deliveries.findById(id).orElseThrow().getRecipientUserId().equals(care.getId()))
                commands.send(id);
        verify(push, never()).send(any(), any(), any());
    }

    @Test
    void oneBrowserRebindingDoesNotSendOldRoleQueue() throws Exception {
        when(push.enabled()).thenReturn(true);
        var sub = subscribe(person, "c");
        commands.generate(due().getId(), now);
        var pending =
                deliveries.findPushPending(org.springframework.data.domain.PageRequest.of(0, 100));
        sub.bind(care.getId(), sub.getEndpoint(), sub.getP256dh(), sub.getAuth());
        subscriptions.saveAndFlush(sub);
        for (var id : pending)
            if (deliveries.findById(id).orElseThrow().getRecipientUserId().equals(person.getId()))
                commands.send(id);
        verify(push, never()).send(any(), any(), any());
    }

    @Test
    void subscribeValidatesEndpointAndRequiresConfiguration() throws Exception {
        when(push.enabled()).thenReturn(false);
        mvc.perform(
                        post("/api/push/subscriptions")
                                .header("Authorization", token(person))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"endpoint\":\"https://fcm.googleapis.com/fcm/send/test\",\"keys\":{\"p256dh\":\"invalid\",\"auth\":\"invalid\"}}"))
                .andExpect(status().isServiceUnavailable());
        when(push.enabled()).thenReturn(true);
        mvc.perform(
                        post("/api/push/subscriptions")
                                .header("Authorization", token(person))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"endpoint\":\"http://127.0.0.1:8080/private\",\"keys\":{\"p256dh\":\"invalid\",\"auth\":\"invalid\"}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void allReadAlsoIncludesMedicationNotices() throws Exception {
        commands.generate(due().getId(), now);
        mvc.perform(patch("/api/notifications/read-all").header("Authorization", token(person)))
                .andExpect(status().isNoContent());
        assertThat(list(person).path("unreadCount").asInt()).isZero();
    }

    @Test
    void subscriptionApiIsIdempotentAndExplicitRebindingMovesOnlyThatBrowser() throws Exception {
        when(push.enabled()).thenReturn(true);
        String endpoint = "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID();
        byte[] point =
                HexFormat.of()
                        .parseHex(
                                "046b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c2964fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5");
        String body =
                json.writeValueAsString(
                        Map.of(
                                "endpoint",
                                endpoint,
                                "keys",
                                Map.of(
                                        "p256dh",
                                        Base64.getUrlEncoder()
                                                .withoutPadding()
                                                .encodeToString(point),
                                        "auth",
                                        Base64.getUrlEncoder()
                                                .withoutPadding()
                                                .encodeToString(new byte[16]))));
        String check = json.writeValueAsString(Map.of("endpoint", endpoint));
        for (int i = 0; i < 2; i++)
            mvc.perform(
                            post("/api/push/subscriptions")
                                    .header("Authorization", token(person))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                    .andExpect(status().isNoContent());
        mvc.perform(
                        post("/api/push/subscriptions/check")
                                .header("Authorization", token(person))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(check))
                .andExpect(jsonPath("$.subscribed").value(true));
        mvc.perform(
                        post("/api/push/subscriptions/check")
                                .header("Authorization", token(care))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(check))
                .andExpect(jsonPath("$.subscribed").value(false));
        mvc.perform(
                        post("/api/push/subscriptions")
                                .header("Authorization", token(care))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isNoContent());
        mvc.perform(
                        delete("/api/push/subscriptions")
                                .header("Authorization", token(person))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(check))
                .andExpect(status().isNoContent());
        mvc.perform(
                        post("/api/push/subscriptions/check")
                                .header("Authorization", token(care))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(check))
                .andExpect(jsonPath("$.subscribed").value(true));
        for (int i = 0; i < 2; i++)
            mvc.perform(
                            delete("/api/push/subscriptions")
                                    .header("Authorization", token(care))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(check))
                    .andExpect(status().isNoContent());
        mvc.perform(
                        post("/api/push/subscriptions/check")
                                .header("Authorization", token(care))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(check))
                .andExpect(jsonPath("$.subscribed").value(false));
    }
}
