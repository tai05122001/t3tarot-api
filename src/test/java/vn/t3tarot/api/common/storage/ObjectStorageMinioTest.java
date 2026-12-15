package vn.t3tarot.api.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.services.s3.S3Client;

@Testcontainers
class ObjectStorageMinioTest {

    private static final String MINIO_IMAGE = "bitnamilegacy/minio:2025.7.23-debian-12-r5";
    private static final int MINIO_PORT = 9000;
    private static final String CONTENT_LENGTH = "content-length";

    private static final GenericContainer<?> MINIO = new GenericContainer<>(MINIO_IMAGE)
            .withEnv("MINIO_ROOT_USER", StorageTestSupport.ACCESS_KEY)
            .withEnv("MINIO_ROOT_PASSWORD", StorageTestSupport.SECRET_KEY)
            .withExposedPorts(MINIO_PORT)
            .waitingFor(Wait.forHttp("/minio/health/ready").forPort(MINIO_PORT));

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private static final SecureRandom RANDOM = new SecureRandom();

    private static String endpoint;
    private static ObjectStorage storage;
    private static SimpleMeterRegistry registry;

    @BeforeAll
    static void startMinio() {
        MINIO.start();
        endpoint = "http://" + MINIO.getHost() + ":" + MINIO.getMappedPort(MINIO_PORT);
        ObjectStorageProperties properties = StorageTestSupport.properties(endpoint);
        try (S3Client admin = new ObjectStorageConfig().s3Client(properties)) {
            admin.createBucket(request -> request.bucket(StorageTestSupport.BUCKET));
        }
        registry = new SimpleMeterRegistry();
        storage = StorageTestSupport.storage(properties, registry);
    }

    @AfterAll
    static void stopMinio() {
        registry.close();
        MINIO.stop();
    }

    private static byte[] randomBytes(int size) {
        byte[] bytes = new byte[size];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static HttpResponse<String> put(PresignedUpload upload, byte[] body, Map<String, String> overrides)
            throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(upload.url())
                .timeout(Duration.ofSeconds(10))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(body));
        upload.requiredHeaders().forEach((name, value) -> {
            if (!CONTENT_LENGTH.equals(name) && !overrides.containsKey(name)) {
                request.header(name, value);
            }
        });
        overrides.forEach(request::header);
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static HttpResponse<byte[]> get(URI url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(10)).GET().build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    @Test
    void roundTripsUploadHeadDownloadAndIdempotentDelete() throws Exception {
        ObjectKey key = ObjectKey.of("it/round-trip.bin");
        byte[] content = randomBytes(1500);

        PresignedUpload upload = storage.presignUpload(key, "application/octet-stream", content.length);
        HttpResponse<String> uploadResponse = put(upload, content, Map.of());
        assertThat(uploadResponse.statusCode()).isEqualTo(200);

        assertThat(storage.head(key))
                .hasValueSatisfying(info -> {
                    assertThat(info.contentLength()).isEqualTo(content.length);
                    assertThat(info.contentType()).isEqualTo("application/octet-stream");
                });

        PresignedDownload download = storage.presignDownload(key, Duration.ofMinutes(1));
        HttpResponse<byte[]> downloadResponse = get(download.url());
        assertThat(downloadResponse.statusCode()).isEqualTo(200);
        assertThat(downloadResponse.body()).isEqualTo(content);

        storage.delete(key);
        assertThat(storage.head(key)).isEmpty();
        storage.delete(key);
        assertThat(storage.head(key)).isEmpty();
        assertThat(registry.find(ObjectStorage.ERROR_METRIC).counters()).isEmpty();
    }

    @Test
    void headIsEmptyForNeverUploadedKey() {
        assertThat(storage.head(ObjectKey.of("it/never-uploaded.bin"))).isEmpty();
    }

    @Test
    void rejectsUploadWhoseContentLengthDiffersFromSignedLength() throws Exception {
        ObjectKey key = ObjectKey.of("it/wrong-length.bin");
        PresignedUpload upload = storage.presignUpload(key, "application/octet-stream", 100);

        HttpResponse<String> oversized = put(upload, randomBytes(101), Map.of());
        HttpResponse<String> undersized = put(upload, randomBytes(99), Map.of());

        assertThat(oversized.statusCode()).isGreaterThanOrEqualTo(400);
        assertThat(undersized.statusCode()).isGreaterThanOrEqualTo(400);
        assertThat(storage.head(key)).isEmpty();
    }

    @Test
    void rejectsUploadWithDifferentContentType() throws Exception {
        ObjectKey key = ObjectKey.of("it/wrong-type.bin");
        PresignedUpload upload = storage.presignUpload(key, "image/png", 64);

        HttpResponse<String> response = put(upload, randomBytes(64), Map.of("content-type", "text/html"));

        assertThat(response.statusCode()).isGreaterThanOrEqualTo(400);
        assertThat(storage.head(key)).isEmpty();
    }

    @Test
    void rejectsUploadToDifferentKey() throws Exception {
        PresignedUpload upload = storage.presignUpload(ObjectKey.of("it/signed-key.bin"), "image/png", 64);
        URI tampered = URI.create(upload.url().toString().replace("signed-key", "other-key"));

        HttpRequest request = HttpRequest.newBuilder(tampered)
                .header("content-type", "image/png")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(randomBytes(64)))
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isGreaterThanOrEqualTo(400);
        assertThat(storage.head(ObjectKey.of("it/other-key.bin"))).isEmpty();
    }

    @Test
    void rejectsExpiredUploadUrl() throws Exception {
        ObjectStorage shortLived = StorageTestSupport.storage(
                StorageTestSupport.properties(endpoint, Duration.ofSeconds(1), Duration.ofSeconds(3), Duration.ofSeconds(10)),
                registry);
        ObjectKey key = ObjectKey.of("it/expired.bin");
        PresignedUpload upload = shortLived.presignUpload(key, "image/png", 64);

        await().pollDelay(Duration.ofMillis(2500)).atMost(Duration.ofSeconds(5)).until(() -> true);
        HttpResponse<String> response = put(upload, randomBytes(64), Map.of());

        assertThat(response.statusCode()).isGreaterThanOrEqualTo(400);
        assertThat(storage.head(key)).isEmpty();
    }

    @Test
    void rejectsExpiredDownloadUrl() throws Exception {
        ObjectKey key = ObjectKey.of("it/expired-download.bin");
        byte[] content = randomBytes(32);
        assertThat(put(storage.presignUpload(key, "application/octet-stream", content.length), content, Map.of())
                        .statusCode())
                .isEqualTo(200);
        PresignedDownload download = storage.presignDownload(key, Duration.ofSeconds(1));

        await().pollDelay(Duration.ofMillis(2500)).atMost(Duration.ofSeconds(5)).until(() -> true);

        assertThat(get(download.url()).statusCode()).isGreaterThanOrEqualTo(400);
        storage.delete(key);
    }
}
