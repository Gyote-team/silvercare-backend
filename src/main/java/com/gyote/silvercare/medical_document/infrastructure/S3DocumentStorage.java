package com.gyote.silvercare.medical_document.infrastructure;

import com.gyote.silvercare.global.config.ConditionalOnStorageType;
import com.gyote.silvercare.global.config.StorageType;
import com.gyote.silvercare.medical_document.domain.DocumentStorageException;
import com.gyote.silvercare.medical_document.domain.DocumentStoragePort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.time.Duration;

/** S3에 원본을 저장하는 구현입니다. 오브젝트 키는 storageKey를 그대로 씁니다. */
@Component
@ConditionalOnStorageType(StorageType.S3)
public class S3DocumentStorage implements DocumentStoragePort {

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;

    public S3DocumentStorage(
            S3Client s3,
            S3Presigner presigner,
            @Value("${silvercare.storage.s3.bucket}") String bucket
    ) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = bucket;
    }

    /** storageKey 원본을 ttl 동안만 열 수 있는 GET presigned URL을 반환합니다. */
    @Override
    public String createSignedUrl(String storageKey, Duration ttl) {
        try {
            return presigner.presignGetObject(presign -> presign
                    .signatureDuration(ttl)
                    .getObjectRequest(get -> get.bucket(bucket).key(storageKey))).url().toString();
        } catch (SdkException e) {
            throw new DocumentStorageException("서명 URL을 발급하지 못했습니다.", e);
        }
    }

    /** 원본 바이트를 Content-Type과 함께 저장합니다. 반환값은 없습니다. */
    @Override
    public void storeOriginal(String storageKey, byte[] content, String mimeType) {
        try {
            s3.putObject(put -> put.bucket(bucket).key(storageKey).contentType(mimeType),
                    RequestBody.fromBytes(content));
        } catch (SdkException e) {
            throw new DocumentStorageException("원본 파일을 저장하지 못했습니다.", e);
        }
    }

    /** 원본을 지웁니다. S3는 없는 키를 지워도 성공하며, 반환값은 없습니다. */
    @Override
    public void deleteOriginal(String storageKey) {
        try {
            s3.deleteObject(delete -> delete.bucket(bucket).key(storageKey));
        } catch (SdkException e) {
            throw new DocumentStorageException("원본 파일을 삭제하지 못했습니다.", e);
        }
    }
}
