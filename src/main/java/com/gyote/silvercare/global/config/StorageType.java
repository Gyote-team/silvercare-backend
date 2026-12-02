package com.gyote.silvercare.global.config;

import java.util.Locale;

/** 원본 저장소 종류입니다. silvercare.storage.type(STORAGE_TYPE) 값으로 고릅니다. */
public enum StorageType {
    LOCAL, S3;

    /**
     * 앞뒤 공백을 지우고 대소문자 구분 없이 판단합니다. 빈 값·local은 LOCAL, s3는 S3입니다.
     * 그 밖의 값이면 IllegalStateException을 던져 기동을 멈춥니다.
     */
    public static StorageType from(String raw) {
        String value = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "", "local" -> LOCAL;
            case "s3" -> S3;
            default -> throw new IllegalStateException("STORAGE_TYPE은 local 또는 s3만 쓸 수 있습니다.");
        };
    }
}
