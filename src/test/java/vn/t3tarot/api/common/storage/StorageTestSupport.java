package vn.t3tarot.api.common.storage;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;

final class StorageTestSupport {

    static final String BUCKET = "t3tarot-test";
    static final String ACCESS_KEY = "test-access-key-id";
    static final String SECRET_KEY = "test-secret-access-key-value";
    static final long MAX_OBJECT_BYTES = 2_097_152L;

    private StorageTestSupport() {
    }

    static ObjectStorageProperties properties(String endpoint) {
        return properties(endpoint, Duration.ofMinutes(5), Duration.ofSeconds(3), Duration.ofSeconds(10));
    }

    static ObjectStorageProperties properties(
            String endpoint, Duration presignTtl, Duration connectTimeout, Duration readTimeout) {
        return new ObjectStorageProperties(
                true,
                endpoint,
                "us-east-1",
                BUCKET,
                ACCESS_KEY,
                SECRET_KEY,
                true,
                connectTimeout,
                readTimeout,
                presignTtl,
                MAX_OBJECT_BYTES);
    }

    static ObjectStorage storage(ObjectStorageProperties properties, MeterRegistry registry) {
        ObjectStorageConfig config = new ObjectStorageConfig();
        return new ObjectStorage(config.s3Client(properties), config.s3Presigner(properties), properties, registry);
    }
}
