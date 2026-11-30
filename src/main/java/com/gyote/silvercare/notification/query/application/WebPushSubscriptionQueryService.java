package com.gyote.silvercare.notification.query.application;

import com.gyote.silvercare.notification.domain.WebPushEndpoint;
import com.gyote.silvercare.notification.domain.repository.WebPushSubscriptionRepository;
import com.gyote.silvercare.notification.query.model.WebPushSubscriptionStateView;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class WebPushSubscriptionQueryService {
    private final WebPushSubscriptionRepository subscriptions;

    public WebPushSubscriptionQueryService(WebPushSubscriptionRepository s) {
        subscriptions = s;
    }

    /** 현재 역할 계정에 연결된 브라우저 구독인지 확인한다. 다른 역할의 구독 정보는 반환하지 않는다. */
    public WebPushSubscriptionStateView state(UUID recipient, String endpoint) {
        return new WebPushSubscriptionStateView(
                subscriptions
                        .findByEndpointHash(WebPushEndpoint.hash(endpoint))
                        .filter(s -> s.isActive() && s.getRecipientUserId().equals(recipient))
                        .isPresent());
    }
}
