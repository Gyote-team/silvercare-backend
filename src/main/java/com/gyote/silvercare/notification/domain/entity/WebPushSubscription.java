package com.gyote.silvercare.notification.domain.entity;

import jakarta.persistence.*;

import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "web_push_subscriptions")
@Getter
@NoArgsConstructor
public class WebPushSubscription {
    @Id private UUID id;

    @Column(name = "recipient_user_id", nullable = false)
    private UUID recipientUserId;

    @Column(name = "endpoint_hash", nullable = false, unique = true, length = 64)
    private String endpointHash;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String endpoint;

    @Column(nullable = false, length = 100)
    private String p256dh;

    @Column(nullable = false, length = 30)
    private String auth;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** 사용자가 직접 허용한 브라우저 구독을 현재 역할 계정에 연결한다. */
    public static WebPushSubscription create(
            UUID user, String hash, String endpoint, String key, String auth) {
        var s = new WebPushSubscription();
        s.id = UUID.randomUUID();
        s.createdAt = Instant.now();
        s.endpointHash = hash;
        s.bind(user, endpoint, key, auth);
        return s;
    }

    /** 같은 브라우저에서 알림을 다시 켜면 현재 역할 계정에만 전달한다. */
    public void bind(UUID user, String endpoint, String key, String auth) {
        this.recipientUserId = user;
        this.endpoint = endpoint;
        this.p256dh = key;
        this.auth = auth;
        this.active = true;
        this.updatedAt = Instant.now();
    }

    /** 만료되거나 사용자가 끈 구독을 비활성화한다. */
    public void disable() {
        active = false;
        updatedAt = Instant.now();
    }
}
