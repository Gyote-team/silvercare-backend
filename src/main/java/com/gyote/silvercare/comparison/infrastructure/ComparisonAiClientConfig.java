package com.gyote.silvercare.comparison.infrastructure;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/** AI Backend 주소가 설정된 경우에만 비교 클라이언트를 등록합니다. */
@Configuration
public class ComparisonAiClientConfig {

    @Bean
    @ConditionalOnProperty(prefix = "silvercare.ai", name = "base-url")
    ComparisonAiClient comparisonAiClient(
            RestClient.Builder builder,
            @Value("${silvercare.ai.base-url:}") String baseUrl,
            @Value("${silvercare.ai.internal-token:}") String internalToken,
            @Value("${silvercare.ai.connect-timeout:2s}") Duration connectTimeout,
            @Value("${silvercare.ai.comparison-read-timeout:60s}") Duration readTimeout
    ) {
        // Uvicorn은 평문 HTTP/2(h2c) 업그레이드를 지원하지 않는다. AiResultGenerationClientConfig와
        // 같은 이유로 HTTP/1.1로 고정한다. 비교 요청도 본문을 보내므로 고정하지 않으면 본문이 유실된다.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        builder.requestFactory(requestFactory);
        return new ComparisonAiClient(builder, baseUrl, internalToken);
    }
}
