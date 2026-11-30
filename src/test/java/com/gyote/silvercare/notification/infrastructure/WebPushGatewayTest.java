package com.gyote.silvercare.notification.infrastructure;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.notification.domain.WebPushEndpoint;
import com.gyote.silvercare.notification.domain.entity.WebPushSubscription;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.io.ByteArrayOutputStream;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.security.*;
import java.security.interfaces.*;
import java.security.spec.ECGenParameterSpec;
import java.util.*;
import java.util.concurrent.*;

class WebPushGatewayTest {
    record Keys(String pub, String priv) {}

    Keys keys() throws Exception {
        var generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        var pair = generator.generateKeyPair();
        var pub = (ECPublicKey) pair.getPublic();
        byte[] raw = new byte[65];
        raw[0] = 4;
        put(raw, 1, pub.getW().getAffineX().toByteArray());
        put(raw, 33, pub.getW().getAffineY().toByteArray());
        byte[] priv = new byte[32];
        put(priv, 0, ((ECPrivateKey) pair.getPrivate()).getS().toByteArray());
        return new Keys(
                Base64.getUrlEncoder().withoutPadding().encodeToString(raw),
                Base64.getUrlEncoder().withoutPadding().encodeToString(priv));
    }

    void put(byte[] out, int offset, byte[] bytes) {
        int len = Math.min(bytes.length, 32);
        System.arraycopy(bytes, bytes.length - len, out, offset + 32 - len, len);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void realVapidAndPayloadEncryptionUseBoundedTransportWithoutHealthData() throws Exception {
        var server = keys();
        var browser = keys();
        var client = mock(HttpClient.class);
        var response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(201);
        when(client.send(any(java.net.http.HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response);
        var gateway =
                new WebPushGateway(
                        true,
                        server.pub(),
                        server.priv(),
                        "mailto:test@example.com",
                        new ObjectMapper(),
                        client);
        UUID recipient = UUID.randomUUID(), notification = UUID.randomUUID();
        var subscription =
                WebPushSubscription.create(
                        recipient,
                        "a".repeat(64),
                        "https://fcm.googleapis.com/fcm/send/test",
                        browser.pub(),
                        Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]));
        assertThat(gateway.send(subscription, notification, recipient)).isEqualTo(201);
        var capture = ArgumentCaptor.forClass(java.net.http.HttpRequest.class);
        verify(client).send(capture.capture(), any(HttpResponse.BodyHandler.class));
        var request = capture.getValue();
        assertThat(request.headers().firstValue("Content-Encoding")).contains("aes128gcm");
        assertThat(request.headers().firstValue("Authorization").orElseThrow())
                .startsWith("vapid ");
        assertThat(request.timeout()).contains(java.time.Duration.ofSeconds(5));
        var bytes = new ByteArrayOutputStream();
        var done = new CompletableFuture<Void>();
        request.bodyPublisher()
                .orElseThrow()
                .subscribe(
                        new java.util.concurrent.Flow.Subscriber<ByteBuffer>() {
                            public void onSubscribe(java.util.concurrent.Flow.Subscription s) {
                                s.request(Long.MAX_VALUE);
                            }

                            public void onNext(ByteBuffer b) {
                                byte[] data = new byte[b.remaining()];
                                b.get(data);
                                bytes.writeBytes(data);
                            }

                            public void onError(Throwable t) {
                                done.completeExceptionally(t);
                            }

                            public void onComplete() {
                                done.complete(null);
                            }
                        });
        done.get(1, TimeUnit.SECONDS);
        assertThat(bytes.size()).isGreaterThan(100);
        assertThat(bytes.toString(java.nio.charset.StandardCharsets.UTF_8))
                .doesNotContain(notification.toString(), recipient.toString());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://127.0.0.1/private",
                "https://127.0.0.1/private",
                "https://fcm.googleapis.com.evil.example/send",
                "https://user@fcm.googleapis.com/send",
                "https://fcm.googleapis.com:8443/send",
                "https://fcm.googleapis.com/send#fragment"
            })
    void rejectsUnsafeSubscriptionEndpoints(String endpoint) throws Exception {
        var browser = keys();
        String auth = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]);
        assertThatThrownBy(() -> WebPushEndpoint.validate(endpoint, browser.pub(), auth))
                .isInstanceOf(BusinessException.class);
    }
}
