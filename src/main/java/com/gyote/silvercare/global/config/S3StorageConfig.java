package com.gyote.silvercare.global.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

/**
 * silvercare.storage.type이 s3일 때(앞뒤 공백·대소문자 무시) 쓰는 S3 클라이언트 설정입니다.
 * 인증은 AWS SDK 기본 자격 증명 체인을 씁니다.
 */
@Configuration
@ConditionalOnStorageType(StorageType.S3)
public class S3StorageConfig {

    private static final String DEFAULT_REGION = "ap-northeast-2";

    private final Region region;
    private final String endpoint;

    public S3StorageConfig(
            @Value("${silvercare.storage.s3.bucket:}") String bucket,
            @Value("${silvercare.storage.s3.region:}") String region,
            @Value("${silvercare.storage.s3.endpoint:}") String endpoint
    ) {
        if (!StringUtils.hasText(bucket)) {
            throw new IllegalStateException(
                    "silvercare.storage.type이 s3이면 silvercare.storage.s3.bucket(S3_BUCKET)이 필요합니다.");
        }
        this.region = Region.of(StringUtils.hasText(region) ? region : DEFAULT_REGION);
        this.endpoint = endpoint;
    }

    /** 원본 저장·삭제에 쓰는 S3 클라이언트를 반환합니다. */
    @Bean
    public S3Client s3Client() {
        // JDK HttpURLConnection 기반 클라이언트를 써서 Apache HttpClient 5에 의존하지 않습니다.
        S3ClientBuilder builder = S3Client.builder()
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .region(region);
        if (StringUtils.hasText(endpoint)) {
            // S3 호환 저장소는 버킷 서브도메인, aws-chunked 본문, SDK 기본 체크섬을 지원하지 않을 수 있습니다.
            builder.endpointOverride(URI.create(endpoint))
                    .serviceConfiguration(S3Configuration.builder()
                            .pathStyleAccessEnabled(true)
                            .chunkedEncodingEnabled(false)
                            .build())
                    .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                    .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED);
        }
        return builder.build();
    }

    /** 서명 URL 발급에 쓰는 S3 presigner를 반환합니다. */
    @Bean
    public S3Presigner s3Presigner() {
        S3Presigner.Builder builder = S3Presigner.builder().region(region);
        if (StringUtils.hasText(endpoint)) {
            // 체크섬·chunked는 요청 본문 전송 설정이라 서명 URL 생성에는 필요 없어 pathStyle만 맞춥니다.
            builder.endpointOverride(URI.create(endpoint))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
        }
        return builder.build();
    }
}
