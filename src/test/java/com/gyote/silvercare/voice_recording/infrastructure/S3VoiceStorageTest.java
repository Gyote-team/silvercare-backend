package com.gyote.silvercare.voice_recording.infrastructure;

import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.voice_recording.error.VoiceRecordingErrorCode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** S3 음성 저장소의 버킷·키 전달과 실패 변환을 확인한다. AWS를 부르지 않는다. */
class S3VoiceStorageTest {

    private static final String KEY = "voice/patient/recording.webm";

    private final S3Client s3 = mock(S3Client.class, CALLS_REAL_METHODS);
    private final S3VoiceStorage storage = new S3VoiceStorage(s3, "test-bucket");

    @Test
    void storePutsObject() throws Exception {
        doReturn(null).when(s3).putObject(any(PutObjectRequest.class), any(RequestBody.class));

        storage.store(KEY, new byte[] {1, 2});

        var request = ArgumentCaptor.forClass(PutObjectRequest.class);
        var body = ArgumentCaptor.forClass(RequestBody.class);
        verify(s3).putObject(request.capture(), body.capture());
        assertThat(request.getValue())
                .isEqualTo(PutObjectRequest.builder().bucket("test-bucket").key(KEY).build());
        assertThat(body.getValue().contentStreamProvider().newStream())
                .hasBinaryContent(new byte[] {1, 2});
    }

    @Test
    void removeDeletesObject() {
        doReturn(null).when(s3).deleteObject(any(DeleteObjectRequest.class));

        storage.remove(KEY);

        verify(s3).deleteObject(DeleteObjectRequest.builder().bucket("test-bucket").key(KEY).build());
    }

    @Test
    void failuresBecomeUnavailable() {
        doThrow(SdkClientException.create("down")).when(s3)
                .putObject(any(PutObjectRequest.class), any(RequestBody.class));
        doThrow(SdkClientException.create("down")).when(s3).deleteObject(any(DeleteObjectRequest.class));

        var expected = new BusinessException(VoiceRecordingErrorCode.UNAVAILABLE);
        assertThatThrownBy(() -> storage.store(KEY, new byte[] {1}))
                .isInstanceOf(BusinessException.class).hasMessage(expected.getMessage());
        assertThatThrownBy(() -> storage.remove(KEY))
                .isInstanceOf(BusinessException.class).hasMessage(expected.getMessage());
    }

    @Test
    void rejectsKeyOutsideVoiceArea() {
        assertThatThrownBy(() -> storage.store("documents/a.pdf", new byte[] {1}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.remove("documents/a.pdf"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(s3);
    }
}
