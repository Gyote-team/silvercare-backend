package com.gyote.silvercare.medical_document.infrastructure;

import com.gyote.silvercare.medical_document.domain.DocumentStorageException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** S3 원본 저장소가 버킷·키·Content-Type을 그대로 전달하고 실패를 변환하는지 확인하는 테스트입니다. AWS를 부르지 않습니다. */
class S3DocumentStorageTest {

    private static final String KEY = "documents/a/original.pdf";
    private static final byte[] CONTENT = {1, 2, 3};

    // Consumer를 받는 default 메서드가 요청 객체를 받는 메서드로 이어지도록 실제 메서드를 부릅니다.
    private final S3Client s3 = mock(S3Client.class, CALLS_REAL_METHODS);
    private final S3Presigner presigner = mock(S3Presigner.class);
    private final S3DocumentStorage storage = new S3DocumentStorage(s3, presigner, "test-bucket");

    @Test
    void storeOriginalPutsObjectWithContentType() throws Exception {
        doReturn(null).when(s3).putObject(any(PutObjectRequest.class), any(RequestBody.class));

        storage.storeOriginal(KEY, CONTENT, "application/pdf");

        var request = ArgumentCaptor.forClass(PutObjectRequest.class);
        var body = ArgumentCaptor.forClass(RequestBody.class);
        verify(s3).putObject(request.capture(), body.capture());
        assertThat(request.getValue()).isEqualTo(PutObjectRequest.builder()
                .bucket("test-bucket").key(KEY).contentType("application/pdf").build());
        assertThat(body.getValue().contentStreamProvider().newStream()).hasBinaryContent(CONTENT);
    }

    @Test
    void deleteOriginalDeletesObject() {
        doReturn(null).when(s3).deleteObject(any(DeleteObjectRequest.class));

        storage.deleteOriginal(KEY);

        verify(s3).deleteObject(DeleteObjectRequest.builder().bucket("test-bucket").key(KEY).build());
    }

    @Test
    void createSignedUrlPresignsBrowserGet() {
        try (S3Presigner local = S3Presigner.builder().region(Region.AP_NORTHEAST_2)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("test", "test"))).build()) {
            URI url = URI.create(new S3DocumentStorage(s3, local, "test-bucket")
                    .createSignedUrl(KEY, Duration.ofMinutes(5)));

            assertThat(url.getHost()).isEqualTo("test-bucket.s3.ap-northeast-2.amazonaws.com");
            assertThat(url.getPath()).isEqualTo("/" + KEY);
            // 브라우저가 추가 헤더 없이 열 수 있도록 host만 서명해야 합니다.
            assertThat(url.getQuery().split("&")).contains("X-Amz-Expires=300", "X-Amz-SignedHeaders=host");
        }
    }

    @Test
    void storeFailureBecomesDocumentStorageException() {
        var cause = S3Exception.builder().statusCode(503).message("down").build();
        doThrow(cause).when(s3).putObject(any(PutObjectRequest.class), any(RequestBody.class));

        assertThatThrownBy(() -> storage.storeOriginal(KEY, CONTENT, "application/pdf"))
                .isInstanceOf(DocumentStorageException.class).hasCause(cause);
    }

    @Test
    void deleteFailureBecomesDocumentStorageException() {
        var cause = SdkClientException.create("no credentials");
        doThrow(cause).when(s3).deleteObject(any(DeleteObjectRequest.class));

        assertThatThrownBy(() -> storage.deleteOriginal(KEY))
                .isInstanceOf(DocumentStorageException.class).hasCause(cause);
    }

    @Test
    void presignFailureBecomesDocumentStorageException() {
        var cause = SdkClientException.create("no credentials");
        doThrow(cause).when(presigner).presignGetObject(any(Consumer.class));

        assertThatThrownBy(() -> storage.createSignedUrl(KEY, Duration.ofMinutes(5)))
                .isInstanceOf(DocumentStorageException.class).hasCause(cause);
    }
}
