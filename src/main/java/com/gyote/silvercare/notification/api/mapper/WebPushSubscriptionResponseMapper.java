package com.gyote.silvercare.notification.api.mapper;

import com.gyote.silvercare.notification.api.dto.response.WebPushSubscriptionStateResponseDto;
import com.gyote.silvercare.notification.query.model.WebPushSubscriptionStateView;

import org.springframework.stereotype.Component;

@Component
public class WebPushSubscriptionResponseMapper {
    /** 구독 상태 조회 모델을 HTTP 응답으로 변환한다. */
    public WebPushSubscriptionStateResponseDto toResponse(WebPushSubscriptionStateView view) {
        return new WebPushSubscriptionStateResponseDto(view.subscribed());
    }
}
