package com.gyote.silvercare.global.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.type.AnnotatedTypeMetadata;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * silvercare.storage.type이 지정한 저장소 종류일 때만 빈을 등록합니다. 값은 StorageType.from 규칙으로 판단합니다.
 * local·s3가 아닌 값이면 조건을 평가하는 시점에 예외가 나서 기동이 바로 실패합니다.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Conditional(ConditionalOnStorageType.OnStorageTypeCondition.class)
public @interface ConditionalOnStorageType {

    StorageType value();

    class OnStorageTypeCondition implements Condition {
        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            Object expected = metadata.getAnnotationAttributes(ConditionalOnStorageType.class.getName()).get("value");
            return StorageType.from(context.getEnvironment().getProperty("silvercare.storage.type", "")) == expected;
        }
    }
}
