package com.umc.reply.global.external.storage;

import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

/** 파일 저장소(S3). 파일은 앱이 직접 올리고 서버는 주소 발급, 확인, 삭제만 한다. */
@Component
public class StorageClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final String bucket;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    public StorageClient(
            @Value("${reply.storage.bucket}") String bucket,
            @Value("${reply.storage.region}") String region) {
        this.bucket = bucket;
        this.s3Client =
                S3Client.builder()
                        .region(Region.of(region))
                        .overrideConfiguration(config -> config.apiCallTimeout(TIMEOUT))
                        .build();
        this.s3Presigner =
                S3Presigner.builder().region(Region.of(region)).s3Client(s3Client).build();
    }

    /** PUT으로 한 파일만 올릴 수 있는 주소를 만든다. 형식과 크기가 다르면 저장소가 거절한다. */
    public PresignedUpload presignUpload(
            String key, String contentType, long sizeBytes, Duration validity) {
        PresignedPutObjectRequest presigned =
                s3Presigner.presignPutObject(presign ->
                        presign.signatureDuration(validity)
                                .putObjectRequest(put ->
                                        put.bucket(bucket)
                                                .key(key)
                                                .contentType(contentType)
                                                .contentLength(sizeBytes)));
        return new PresignedUpload(presigned.url().toString(), presigned.expiration());
    }

    /** 이 시간 동안만 파일을 볼 수 있는 주소를 만든다. */
    public String presignDownload(String key, Duration validity) {
        return s3Presigner
                .presignGetObject(presign ->
                        presign.signatureDuration(validity)
                                .getObjectRequest(get -> get.bucket(bucket).key(key)))
                .url()
                .toString();
    }

    /** 이 시간 동안만 파일로 내려받을 수 있는 주소를 만든다. */
    public URI presignAttachment(String key, Duration validity) {
        return URI.create(
                s3Presigner
                        .presignGetObject(presign ->
                                presign.signatureDuration(validity)
                                        .getObjectRequest(get ->
                                                get.bucket(bucket)
                                                        .key(key)
                                                        .responseContentType(
                                                                "application/octet-stream")
                                                        .responseContentDisposition("attachment")))
                        .url()
                        .toString());
    }

    /** 업로드가 끝난 파일인지 확인한다. 외부 호출이므로 트랜잭션 밖에서 부른다. */
    public boolean exists(String key) {
        try {
            s3Client.headObject(head -> head.bucket(bucket).key(key));
            return true;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return false;
            }
            // ListBucket 권한이 없으면 없는 파일에도 403이 온다. 설정 오류이므로 숨기지 않는다.
            throw e;
        }
    }

    /** 없는 파일이어도 성공한다. 외부 호출이므로 트랜잭션 밖에서 부른다. */
    public void delete(String key) {
        s3Client.deleteObject(delete -> delete.bucket(bucket).key(key));
    }

    /** 이 경로로 시작하는 파일을 모두 지운다. 외부 호출이므로 트랜잭션 밖에서 부른다. */
    public void deleteAll(String prefix) {
        s3Client.listObjectsV2Paginator(list -> list.bucket(bucket).prefix(prefix))
                .contents()
                .forEach(file -> delete(file.key()));
    }

    @PreDestroy
    void close() {
        s3Presigner.close();
        s3Client.close();
    }
}
