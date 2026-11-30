package com.gyote.silvercare.notification.command.application;

import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.notification.domain.entity.WebPushSubscription;
import com.gyote.silvercare.notification.domain.repository.WebPushSubscriptionRepository;
import com.gyote.silvercare.notification.error.MedicationNotificationErrorCode;
import com.gyote.silvercare.notification.infrastructure.WebPushGateway;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class WebPushSubscriptionCommandService {
    private final WebPushSubscriptionRepository subscriptions;
    private final WebPushGateway gateway;

    public WebPushSubscriptionCommandService(WebPushSubscriptionRepository s, WebPushGateway g) {
        subscriptions = s;
        gateway = g;
    }

    /** 명시적으로 허용한 구독만 현재 역할 계정에 등록한다. */
    @Transactional
    public void subscribe(UUID recipient, String endpoint, String key, String auth) {
        if (!gateway.enabled())
            throw new BusinessException(MedicationNotificationErrorCode.PUSH_NOT_CONFIGURED);
        com.gyote.silvercare.notification.domain.WebPushEndpoint.validate(endpoint, key, auth);
        String hash = com.gyote.silvercare.notification.domain.WebPushEndpoint.hash(endpoint);
        var existing = subscriptions.findForUpdate(hash);
        if (existing.isPresent()) existing.get().bind(recipient, endpoint, key, auth);
        else {
            try {
                subscriptions.saveAndFlush(
                        WebPushSubscription.create(recipient, hash, endpoint, key, auth));
            } catch (org.springframework.dao.DataIntegrityViolationException conflict) {
                throw new BusinessException(
                        com.gyote.silvercare.global.exception.GlobalErrorCode.CONFLICT);
            }
        }
    }

    /** 현재 계정 소유의 구독만 끄며 이미 꺼진 구독도 같은 결과를 반환한다. */
    @Transactional
    public void unsubscribe(UUID recipient, String endpoint) {
        subscriptions
                .findForUpdate(
                        com.gyote.silvercare.notification.domain.WebPushEndpoint.hash(endpoint))
                .filter(s -> s.getRecipientUserId().equals(recipient))
                .ifPresent(WebPushSubscription::disable);
    }
}
