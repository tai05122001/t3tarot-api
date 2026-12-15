package vn.t3tarot.api.common.storage;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.exception.ApiCallAttemptTimeoutException;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;

@Slf4j
public class ObjectStorage {

    static final String ERROR_METRIC = "object_storage_error_total";
    static final String DURATION_METRIC = "object_storage_duration_seconds";
    static final String OPERATION_TAG = "operation";
    static final String REASON_TAG = "reason";
    static final String OPERATION_PRESIGN_UPLOAD = "presign_upload";
    static final String OPERATION_PRESIGN_DOWNLOAD = "presign_download";
    static final String OPERATION_HEAD = "head";
    static final String OPERATION_DELETE = "delete";
    static final String REASON_TIMEOUT = "timeout";
    static final String REASON_UNAVAILABLE = "unavailable";

    private static final int HTTP_NOT_FOUND = 404;
    private static final int MAX_CAUSE_DEPTH = 10;
    private static final String HOST_HEADER = "host";
    private static final String CONTENT_TYPE_HEADER = "content-type";
    private static final Pattern CONTENT_TYPE = Pattern.compile(
            "[a-z0-9][a-z0-9!#$&^_.+-]{0,126}/[a-z0-9][a-z0-9!#$&^_.+-]{0,126}");

    private final S3Client s3Client;
    private final S3Presigner presigner;
    private final ObjectStorageProperties properties;
    private final MeterRegistry registry;

    ObjectStorage(
            S3Client s3Client, S3Presigner presigner, ObjectStorageProperties properties, MeterRegistry registry) {
        this.s3Client = s3Client;
        this.presigner = presigner;
        this.properties = properties;
        this.registry = registry;
    }

    public PresignedUpload presignUpload(ObjectKey key, String contentType, long contentLength) {
        Objects.requireNonNull(key, "key");
        if (contentLength <= 0 || contentLength > properties.maxObjectBytes()) {
            throw new IllegalArgumentException("content length must be between 1 and " + properties.maxObjectBytes());
        }
        String normalizedContentType = normalizeContentType(contentType);
        try {
            PutObjectRequest putRequest = PutObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(key.value())
                    .contentType(normalizedContentType)
                    .contentLength(contentLength)
                    .build();
            PresignedPutObjectRequest presigned = presigner.presignPutObject(PutObjectPresignRequest.builder()
                    .signatureDuration(properties.presignTtl())
                    .putObjectRequest(putRequest)
                    .build());
            return new PresignedUpload(
                    URI.create(presigned.url().toString()),
                    presigned.httpRequest().method().name(),
                    requiredHeaders(presigned.signedHeaders()),
                    presigned.expiration());
        } catch (SdkException e) {
            throw failure(OPERATION_PRESIGN_UPLOAD, e);
        }
    }

    public PresignedDownload presignDownload(ObjectKey key, Duration ttl) {
        Objects.requireNonNull(key, "key");
        if (ttl == null
                || ttl.compareTo(ObjectStorageProperties.MIN_PRESIGN_TTL) < 0
                || ttl.compareTo(ObjectStorageProperties.MAX_PRESIGN_TTL) > 0) {
            throw new IllegalArgumentException("ttl must be between 1 second and 7 days");
        }
        try {
            PresignedGetObjectRequest presigned = presigner.presignGetObject(GetObjectPresignRequest.builder()
                    .signatureDuration(ttl)
                    .getObjectRequest(GetObjectRequest.builder()
                            .bucket(properties.bucket())
                            .key(key.value())
                            .build())
                    .build());
            return new PresignedDownload(URI.create(presigned.url().toString()), presigned.expiration());
        } catch (SdkException e) {
            throw failure(OPERATION_PRESIGN_DOWNLOAD, e);
        }
    }

    public Optional<StoredObjectInfo> head(ObjectKey key) {
        Objects.requireNonNull(key, "key");
        return timed(OPERATION_HEAD, () -> {
            try {
                HeadObjectResponse response = s3Client.headObject(
                        request -> request.bucket(properties.bucket()).key(key.value()));
                return Optional.of(new StoredObjectInfo(
                        Objects.requireNonNullElse(response.contentLength(), 0L), response.contentType()));
            } catch (S3Exception e) {
                if (e.statusCode() == HTTP_NOT_FOUND) {
                    return Optional.empty();
                }
                throw failure(OPERATION_HEAD, e);
            } catch (SdkException e) {
                throw failure(OPERATION_HEAD, e);
            }
        });
    }

    public void delete(ObjectKey key) {
        Objects.requireNonNull(key, "key");
        timed(OPERATION_DELETE, () -> {
            try {
                s3Client.deleteObject(request -> request.bucket(properties.bucket()).key(key.value()));
                return null;
            } catch (SdkException e) {
                throw failure(OPERATION_DELETE, e);
            }
        });
    }

    private <T> T timed(String operation, Supplier<T> action) {
        return Timer.builder(DURATION_METRIC)
                .tag(OPERATION_TAG, operation)
                .register(registry)
                .record(action);
    }

    private static String normalizeContentType(String contentType) {
        String normalized = contentType == null ? "" : contentType.trim().toLowerCase(Locale.ROOT);
        if (!CONTENT_TYPE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("content type must be a plain type/subtype media type");
        }
        return normalized;
    }

    private static Map<String, String> requiredHeaders(Map<String, List<String>> signedHeaders) {
        Map<String, String> headers = new TreeMap<>();
        signedHeaders.forEach((name, values) -> {
            String lowerName = name.toLowerCase(Locale.ROOT);
            if (!HOST_HEADER.equals(lowerName) && !values.isEmpty()) {
                headers.put(lowerName, String.join(",", values));
            }
        });
        return headers;
    }

    private ApiException failure(String operation, SdkException cause) {
        boolean timeout = isTimeout(cause);
        String reason = timeout ? REASON_TIMEOUT : REASON_UNAVAILABLE;
        Counter.builder(ERROR_METRIC)
                .tag(OPERATION_TAG, operation)
                .tag(REASON_TAG, reason)
                .register(registry)
                .increment();
        log.warn(
                "Object storage call failed operation={} errorType={}",
                operation,
                cause.getClass().getSimpleName());
        CommonErrorCode errorCode = timeout ? CommonErrorCode.UPSTREAM_TIMEOUT : CommonErrorCode.SERVICE_UNAVAILABLE;
        return new ApiException(errorCode, "object storage " + operation + " failed", cause);
    }

    private static boolean isTimeout(Throwable throwable) {
        Throwable current = throwable;
        for (int depth = 0; current != null && depth < MAX_CAUSE_DEPTH; depth++) {
            if (current instanceof ApiCallTimeoutException
                    || current instanceof ApiCallAttemptTimeoutException
                    || current instanceof HttpTimeoutException
                    || current instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
