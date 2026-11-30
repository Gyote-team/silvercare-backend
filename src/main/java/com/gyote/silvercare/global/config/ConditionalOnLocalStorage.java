package com.gyote.silvercare.global.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 원본 저장소가 로컬일 때만 빈을 등록합니다.
 * .env의 "STORAGE_TYPE="처럼 빈 값도 local로 봅니다. local·s3가 아닌 값이면 저장소 빈이 없어 기동이 실패합니다.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnExpression("{'', 'local'}.contains('${silvercare.storage.type:}'.toLowerCase())")
public @interface ConditionalOnLocalStorage {
}
