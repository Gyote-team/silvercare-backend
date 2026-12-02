package com.gyote.silvercare.schedule.query.model;

import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.global.exception.GlobalErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.UUID;

/** 대상과 기간에 묶인 시작 시각·ID 커서. 권한 검사는 별도로 매 요청 수행한다. */
public record ScheduleCursor(Instant startsAt, UUID id) {
    /** 현재 조회 조건과 마지막 일정의 안정된 정렬 키를 인코딩한다. */
    public String encode(UUID patient, LocalDate from, LocalDate to) {
        String value = "1|" + patient + "|" + date(from) + "|" + date(to) + "|" + startsAt + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    /** 형식이 잘못되거나 대상·기간이 달라진 커서를 거절한다. */
    public static ScheduleCursor decode(String value, UUID patient, LocalDate from, LocalDate to) {
        try {
            if (value.isEmpty() || value.length() > 512 || !value.matches("[A-Za-z0-9_-]+"))
                throw new IllegalArgumentException();
            String[] parts = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8).split("\\|", -1);
            if (parts.length != 6 || !parts[0].equals("1") || !parts[1].equals(patient.toString())
                    || !parts[2].equals(date(from)) || !parts[3].equals(date(to))) throw new IllegalArgumentException();
            UUID id = UUID.fromString(parts[5]);
            if (!id.toString().equals(parts[5])) throw new IllegalArgumentException();
            return new ScheduleCursor(Instant.parse(parts[4]), id);
        } catch (RuntimeException invalid) {
            throw new BusinessException(GlobalErrorCode.INVALID_REQUEST);
        }
    }

    private static String date(LocalDate date) { return date == null ? "" : date.toString(); }
}
