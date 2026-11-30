package com.gyote.silvercare.global.config;

import com.gyote.silvercare.medical_document.domain.DocumentStoragePort;
import com.gyote.silvercare.medical_document.infrastructure.LocalDocumentResourceConfig;
import com.gyote.silvercare.medical_document.infrastructure.LocalDocumentStorage;
import com.gyote.silvercare.medical_document.infrastructure.S3DocumentStorage;
import com.gyote.silvercare.voice_recording.domain.VoiceStoragePort;
import com.gyote.silvercare.voice_recording.infrastructure.S3VoiceStorage;
import com.gyote.silvercare.voice_recording.infrastructure.VoiceStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.FileSystemResource;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** 환경변수에 따라 저장소 구현과 S3 클라이언트 설정이 선택되는지 실제 application.yml로 확인합니다. AWS를 부르지 않습니다. */
class StorageTypeConfigTest {

    // 테스트용이 아닌 운영 application.yml의 기본값까지 확인합니다. 파일만 읽으므로 .env는 불러오지 않습니다.
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(context -> {
                try {
                    new YamlPropertySourceLoader()
                            .load("main", new FileSystemResource("src/main/resources/application.yml"))
                            .forEach(context.getEnvironment().getPropertySources()::addLast);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            })
            .withUserConfiguration(S3StorageConfig.class, LocalDocumentResourceConfig.class,
                    LocalDocumentStorage.class, S3DocumentStorage.class,
                    VoiceStorage.class, S3VoiceStorage.class);

    private final ApplicationContextRunner s3Runner = runner.withPropertyValues(
            "STORAGE_TYPE=s3", "S3_BUCKET=test-bucket", "AWS_REGION=", "S3_ENDPOINT=");

    @Test
    void missingTypeSelectsLocal() {
        runner.run(StorageTypeConfigTest::assertLocal);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "local", "LOCAL"})
    void blankOrLocalTypeSelectsLocal(String type) {
        runner.withPropertyValues("STORAGE_TYPE=" + type, "S3_BUCKET=").run(StorageTypeConfigTest::assertLocal);
    }

    @Test
    void s3TypeSelectsS3WithoutLocalDocumentHandler() {
        s3Runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(DocumentStoragePort.class)).isInstanceOf(S3DocumentStorage.class);
            assertThat(context.getBean(VoiceStoragePort.class)).isInstanceOf(S3VoiceStorage.class);
            assertThat(context).doesNotHaveBean(LocalDocumentResourceConfig.class);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void s3TypeWithoutBucketFailsStartup(String bucket) {
        s3Runner.withPropertyValues("S3_BUCKET=" + bucket)
                .run(context -> assertThat(context.getStartupFailure())
                        .rootCause().hasMessageContaining("silvercare.storage.s3.bucket"));
    }

    @Test
    void unknownTypeRegistersNoStorage() {
        runner.withPropertyValues("STORAGE_TYPE=s33").run(context -> assertThat(context)
                .doesNotHaveBean(DocumentStoragePort.class)
                .doesNotHaveBean(VoiceStoragePort.class)
                .doesNotHaveBean(S3Client.class));
    }

    @Test
    void blankRegionUsesSeoul() {
        s3Runner.run(context -> assertThat(region(context.getBean(S3Client.class)))
                .isEqualTo(Region.AP_NORTHEAST_2));
    }

    @Test
    void configuredRegionIsUsed() {
        s3Runner.withPropertyValues("AWS_REGION=us-east-1")
                .run(context -> assertThat(region(context.getBean(S3Client.class))).isEqualTo(Region.US_EAST_1));
    }

    @Test
    void blankEndpointUsesAwsDefault() {
        withFakeCredentials(s3Runner).run(context -> {
            assertThat(context.getBean(S3Client.class).serviceClientConfiguration().endpointOverride()).isEmpty();
            assertThat(signedUrl(context))
                    .startsWith("https://test-bucket.s3.ap-northeast-2.amazonaws.com/documents/a.pdf?");
        });
    }

    @Test
    void configuredEndpointOverridesClientAndPresigner() {
        withFakeCredentials(s3Runner).withPropertyValues("S3_ENDPOINT=https://storage.test:9000").run(context -> {
            S3Client client = context.getBean(S3Client.class);
            assertThat(client.serviceClientConfiguration().endpointOverride())
                    .contains(URI.create("https://storage.test:9000"));
            assertThat(signedUrl(context)).startsWith("https://storage.test:9000/test-bucket/documents/a.pdf?");
        });
    }

    private static void assertLocal(AssertableApplicationContext context) {
        assertThat(context).hasNotFailed();
        assertThat(context.getBean(DocumentStoragePort.class)).isInstanceOf(LocalDocumentStorage.class);
        assertThat(context.getBean(VoiceStoragePort.class)).isInstanceOf(VoiceStorage.class);
        assertThat(context).hasSingleBean(LocalDocumentResourceConfig.class).doesNotHaveBean(S3Client.class);
    }

    // 기본 자격 증명 체인이 실제 키를 찾지 않게 합니다. 실행이 끝나면 시스템 속성은 원래 값으로 돌아갑니다.
    private static ApplicationContextRunner withFakeCredentials(ApplicationContextRunner target) {
        return target.withSystemProperties("aws.accessKeyId=test", "aws.secretAccessKey=test");
    }

    private static Region region(S3Client client) {
        return client.serviceClientConfiguration().region();
    }

    private static String signedUrl(AssertableApplicationContext context) {
        return context.getBean(DocumentStoragePort.class).createSignedUrl("documents/a.pdf", Duration.ofMinutes(5));
    }
}
