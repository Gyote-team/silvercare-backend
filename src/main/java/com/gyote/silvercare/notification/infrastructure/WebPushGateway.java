package com.gyote.silvercare.notification.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gyote.silvercare.notification.domain.entity.WebPushSubscription;

import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.*;
import java.security.Security;
import java.time.Duration;
import java.util.*;

@Component
public class WebPushGateway {
    private final EncryptingPushService service;
    private final String publicKey;
    private final ObjectMapper json;
    private final HttpClient client;

    @org.springframework.beans.factory.annotation.Autowired
    public WebPushGateway(
            @Value("${silvercare.push.enabled:false}") boolean enabled,
            @Value("${silvercare.push.public-key:}") String publicKey,
            @Value("${silvercare.push.private-key:}") String privateKey,
            @Value("${silvercare.push.subject:}") String subject,
            ObjectMapper json)
            throws Exception {
        this(
                enabled,
                publicKey,
                privateKey,
                subject,
                json,
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(3))
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build());
    }

    WebPushGateway(
            boolean enabled,
            String publicKey,
            String privateKey,
            String subject,
            ObjectMapper json,
            HttpClient client)
            throws Exception {
        this.client = client;
        this.publicKey = publicKey;
        this.json = json;
        if (enabled && !publicKey.isBlank() && !privateKey.isBlank() && !subject.isBlank()) {
            if (!subject.startsWith("mailto:") && !subject.startsWith("https://"))
                throw new IllegalArgumentException("Invalid VAPID subject");
            if (Security.getProvider("BC") == null)
                Security.addProvider(new BouncyCastleProvider());
            service = new EncryptingPushService(publicKey, privateKey, subject);
        } else service = null;
    }

    /** 설정이 준비된 경우에만 구독과 외부 푸시 발송을 허용한다. */
    public boolean enabled() {
        return service != null;
    }

    /** 공개키만 브라우저에 반환한다. 비밀키는 서버에 보관한다. */
    public String publicKey() {
        return enabled() ? publicKey : null;
    }

    /** 검증된 구독에 식별자만 암호화해 전달한다. 건강정보와 경로는 브라우저의 현재 권한으로 다시 조회한다. */
    public int send(WebPushSubscription subscription, UUID notification, UUID recipient)
            throws Exception {
        var data =
                json.writeValueAsBytes(
                        Map.of("notificationId", notification, "recipientUserId", recipient));
        var encrypted =
                service.encrypt(
                        new Notification(
                                subscription.getEndpoint(),
                                subscription.getP256dh(),
                                subscription.getAuth(),
                                data,
                                300));
        var request =
                HttpRequest.newBuilder(URI.create(encrypted.getUrl()))
                        .timeout(Duration.ofSeconds(5));
        encrypted.getHeaders().forEach(request::header);
        return client.send(
                        request.POST(HttpRequest.BodyPublishers.ofByteArray(encrypted.getBody()))
                                .build(),
                        HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }

    private static class EncryptingPushService extends PushService {
        EncryptingPushService(String pub, String priv, String subject)
                throws java.security.GeneralSecurityException {
            super(pub, priv, subject);
        }

        nl.martijndwars.webpush.HttpRequest encrypt(Notification n) throws Exception {
            return prepareRequest(n, Encoding.AES128GCM);
        }
    }
}
