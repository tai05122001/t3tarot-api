package vn.t3tarot.api.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ObjectStorageTest {

    private static final ObjectKey KEY = ObjectKey.of("uploads/file-1.png");

    private SimpleMeterRegistry registry;
    private ObjectStorage storage;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        storage = StorageTestSupport.storage(StorageTestSupport.properties("http://localhost:9000"), registry);
    }

    @AfterEach
    void tearDown() {
        registry.close();
    }

    @Nested
    class PresignUpload {

        @ParameterizedTest
        @ValueSource(longs = {0, -1, Long.MIN_VALUE})
        void rejectsNonPositiveContentLength(long contentLength) {
            assertThatThrownBy(() -> storage.presignUpload(KEY, "image/png", contentLength))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @ParameterizedTest
        @ValueSource(longs = {StorageTestSupport.MAX_OBJECT_BYTES + 1, Long.MAX_VALUE})
        void rejectsContentLengthAboveLimit(long contentLength) {
            assertThatThrownBy(() -> storage.presignUpload(KEY, "image/png", contentLength))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "image", "image/png; charset=utf-8", "image/png\r\nx-evil: 1", "/png", "image/"})
        void rejectsInvalidContentType(String contentType) {
            assertThatThrownBy(() -> storage.presignUpload(KEY, contentType, 10))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void rejectsNullKey() {
            assertThatThrownBy(() -> storage.presignUpload(null, "image/png", 10))
                    .isInstanceOf(NullPointerException.class);
        }

        @ParameterizedTest
        @ValueSource(longs = {1, StorageTestSupport.MAX_OBJECT_BYTES})
        void signsContentTypeAndContentLengthWhenWithinLimit(long contentLength) {
            PresignedUpload upload = storage.presignUpload(KEY, "Image/PNG", contentLength);

            assertThat(upload.method()).isEqualTo("PUT");
            assertThat(upload.requiredHeaders())
                    .containsEntry("content-type", "image/png")
                    .containsEntry("content-length", String.valueOf(contentLength))
                    .doesNotContainKey("host");
            assertThat(upload.url().toString())
                    .contains("/" + StorageTestSupport.BUCKET + "/uploads/file-1.png")
                    .contains("X-Amz-Signature=")
                    .containsIgnoringCase("content-length")
                    .containsIgnoringCase("content-type");
            assertThat(upload.expiresAt()).isNotNull();
        }

        @Test
        void expiryFollowsConfiguredTtl() {
            ObjectStorage shortLived = StorageTestSupport.storage(
                    StorageTestSupport.properties(
                            "http://localhost:9000", Duration.ofSeconds(60), Duration.ofSeconds(3), Duration.ofSeconds(10)),
                    registry);

            PresignedUpload upload = shortLived.presignUpload(KEY, "image/png", 10);

            assertThat(upload.url().toString()).contains("X-Amz-Expires=60");
        }

        @Test
        void toStringDoesNotExposeSignedUrl() {
            PresignedUpload upload = storage.presignUpload(KEY, "image/png", 10);

            assertThat(upload.toString()).doesNotContain("X-Amz-Signature").doesNotContain("file-1");
        }

        @Test
        void requiredHeadersAreImmutable() {
            PresignedUpload upload = storage.presignUpload(KEY, "image/png", 10);

            assertThatThrownBy(() -> upload.requiredHeaders().put("x", "y"))
                    .isInstanceOf(UnsupportedOperationException.class);
        }
    }

    @Nested
    class PresignDownload {

        @Test
        void returnsSignedUrlWithRequestedTtl() {
            PresignedDownload download = storage.presignDownload(KEY, Duration.ofSeconds(120));

            assertThat(download.url().toString())
                    .contains("/" + StorageTestSupport.BUCKET + "/uploads/file-1.png")
                    .contains("X-Amz-Expires=120");
            assertThat(download.toString()).doesNotContain("X-Amz-Signature");
        }

        @Test
        void acceptsBoundaryTtls() {
            assertThat(storage.presignDownload(KEY, Duration.ofSeconds(1))).isNotNull();
            assertThat(storage.presignDownload(KEY, Duration.ofDays(7))).isNotNull();
        }

        @Test
        void rejectsTtlOutsideAllowedRange() {
            assertThatThrownBy(() -> storage.presignDownload(KEY, Duration.ZERO))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> storage.presignDownload(KEY, Duration.ofMillis(999)))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> storage.presignDownload(KEY, Duration.ofDays(7).plusSeconds(1)))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> storage.presignDownload(KEY, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void rejectsNullKey() {
            assertThatThrownBy(() -> storage.presignDownload(null, Duration.ofMinutes(1)))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Test
    void headAndDeleteRejectNullKey() {
        assertThatThrownBy(() -> storage.head(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> storage.delete(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void presigningDoesNotRecordErrors() {
        storage.presignUpload(KEY, "image/png", 10);
        storage.presignDownload(KEY, Duration.ofMinutes(1));

        assertThat(registry.find(ObjectStorage.ERROR_METRIC).counters()).isEmpty();
    }
}
