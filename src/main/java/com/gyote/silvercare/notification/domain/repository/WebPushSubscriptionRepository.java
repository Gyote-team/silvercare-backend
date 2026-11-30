package com.gyote.silvercare.notification.domain.repository;

import com.gyote.silvercare.notification.domain.entity.WebPushSubscription;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.*;

public interface WebPushSubscriptionRepository extends JpaRepository<WebPushSubscription, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from WebPushSubscription s where s.endpointHash=:hash")
    Optional<WebPushSubscription> findForUpdate(@Param("hash") String hash);

    Optional<WebPushSubscription> findByEndpointHash(String hash);

    List<WebPushSubscription> findByRecipientUserIdAndActiveTrue(UUID recipient);
}
