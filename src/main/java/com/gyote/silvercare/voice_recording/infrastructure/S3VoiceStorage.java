package com.gyote.silvercare.voice_recording.infrastructure;

import com.gyote.silvercare.global.config.ConditionalOnStorageType;
import com.gyote.silvercare.global.config.StorageType;
import com.gyote.silvercare.global.exception.BusinessException;
import com.gyote.silvercare.voice_recording.domain.VoiceStoragePort;
import com.gyote.silvercare.voice_recording.error.VoiceRecordingErrorCode;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

/** S3의 음성 영역. 오브젝트 키는 서버 생성 키를 그대로 쓴다. */
@Slf4j
@Component
@ConditionalOnStorageType(StorageType.S3)
public class S3VoiceStorage implements VoiceStoragePort {
    private final S3Client s3;
    private final String bucket;

    public S3VoiceStorage(S3Client s3, @Value("${silvercare.storage.s3.bucket}") String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    /** 서버가 생성한 키에 원본을 저장한다. */
    @Override
    public void store(String key, byte[] bytes) {
        requireVoiceKey(key);
        try {
            s3.putObject(put -> put.bucket(bucket).key(key), RequestBody.fromBytes(bytes));
        } catch (SdkException e) {
            throw unavailable(e);
        }
    }

    /** DB 롤백으로 남은 원본만 정리한다. */
    @Override
    public void remove(String key) {
        requireVoiceKey(key);
        try {
            s3.deleteObject(delete -> delete.bucket(bucket).key(key));
        } catch (SdkException e) {
            throw unavailable(e);
        }
    }

    // BusinessException은 원인 예외를 담지 않으므로 S3 오류를 로그로 남긴다.
    private static BusinessException unavailable(SdkException e) {
        log.warn("음성 원본 S3 요청이 실패했습니다.", e);
        return new BusinessException(VoiceRecordingErrorCode.UNAVAILABLE);
    }

    private static void requireVoiceKey(String key) {
        if (!key.startsWith("voice/"))
            throw new IllegalArgumentException("Invalid voice storage key");
    }
}
