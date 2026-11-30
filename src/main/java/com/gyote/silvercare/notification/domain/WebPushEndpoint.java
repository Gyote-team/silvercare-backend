package com.gyote.silvercare.notification.domain;

import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.notification.error.MedicationNotificationErrorCode;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

public final class WebPushEndpoint {
    private WebPushEndpoint() {}

    /** 알림 주소는 신뢰된 HTTPS 푸시 제공자만 허용해 서버 내부 주소 호출을 막는다. */
    public static void validate(String endpoint, String key, String auth) {
        try {
            var uri = URI.create(endpoint);
            String host = uri.getHost();
            boolean provider =
                    host != null
                            && (host.equals("fcm.googleapis.com")
                                    || host.equals("updates.push.services.mozilla.com")
                                    || host.endsWith(".push.services.mozilla.com")
                                    || host.equals("web.push.apple.com")
                                    || host.endsWith(".notify.windows.com"));
            var publicKey = Base64.getUrlDecoder().decode(key);
            var secret = Base64.getUrlDecoder().decode(auth);
            if (endpoint.length() > 2048
                    || !"https".equals(uri.getScheme())
                    || uri.getUserInfo() != null
                    || uri.getFragment() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || !provider
                    || publicKey.length != 65
                    || publicKey[0] != 4
                    || secret.length != 16
                    || !org.bouncycastle.jce.ECNamedCurveTable.getParameterSpec("prime256v1")
                            .getCurve()
                            .decodePoint(publicKey)
                            .isValid()) throw new IllegalArgumentException();
        } catch (RuntimeException e) {
            throw new BusinessException(MedicationNotificationErrorCode.INVALID_SUBSCRIPTION);
        }
    }

    /** 원문 구독 주소 대신 조회 가능한 해시를 만든다. */
    public static String hash(String endpoint) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(endpoint.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid endpoint");
        }
    }
}
