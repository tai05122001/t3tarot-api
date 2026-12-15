package vn.t3tarot.api.common.storage;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ObjectStoragePropertiesTest {

    private static final Validator VALIDATOR =
            Validation.buildDefaultValidatorFactory().getValidator();

    private static ObjectStorageProperties with(
            boolean enabled, String endpoint, String region, String bucket, String accessKey, String secretKey) {
        return new ObjectStorageProperties(
                enabled,
                endpoint,
                region,
                bucket,
                accessKey,
                secretKey,
                false,
                Duration.ofSeconds(3),
                Duration.ofSeconds(10),
                Duration.ofMinutes(5),
                2_097_152L);
    }

    private static List<String> messages(ObjectStorageProperties properties) {
        Set<ConstraintViolation<ObjectStorageProperties>> violations = VALIDATOR.validate(properties);
        return violations.stream().map(ConstraintViolation::getMessage).toList();
    }

    @Nested
    class WhenDisabled {

        @Test
        void isValidWithoutAnyConfiguration() {
            assertThat(messages(with(false, null, null, null, null, null))).isEmpty();
        }
    }

    @Nested
    class WhenEnabled {

        @Test
        void isValidWithFullConfiguration() {
            assertThat(messages(with(true, null, "ap-southeast-1", "bucket", "ak", "sk")))
                    .isEmpty();
        }

        @Test
        void isValidWithHttpEndpoint() {
            assertThat(messages(with(true, "http://localhost:9000", "us-east-1", "bucket", "ak", "sk")))
                    .isEmpty();
        }

        @Test
        void reportsMissingBucket() {
            assertThat(messages(with(true, null, "us-east-1", " ", "ak", "sk")))
                    .containsExactly("t3tarot.storage.bucket is required when t3tarot.storage.enabled=true");
        }

        @Test
        void reportsMissingRegion() {
            assertThat(messages(with(true, null, null, "bucket", "ak", "sk")))
                    .containsExactly("t3tarot.storage.region is required when t3tarot.storage.enabled=true");
        }

        @ParameterizedTest
        @ValueSource(strings = {"missing-access", "missing-secret"})
        void reportsMissingCredentials(String missing) {
            String accessKey = "missing-access".equals(missing) ? "" : "ak";
            String secretKey = "missing-secret".equals(missing) ? null : "sk";

            assertThat(messages(with(true, null, "us-east-1", "bucket", accessKey, secretKey)))
                    .singleElement()
                    .asString()
                    .contains("access-key", "secret-key");
        }

        @Test
        void reportsAllMissingValuesTogether() {
            assertThat(messages(with(true, null, null, null, null, null))).hasSize(3);
        }
    }

    @Nested
    class Constraints {

        @ParameterizedTest
        @ValueSource(strings = {"localhost:9000", "ftp://host", "http://", "not a url", "/relative"})
        void rejectsInvalidEndpoint(String endpoint) {
            assertThat(messages(with(false, endpoint, null, null, null, null)))
                    .containsExactly("t3tarot.storage.endpoint must be an absolute http or https URL when set");
        }

        @Test
        void rejectsNonPositiveMaxObjectBytes() {
            ObjectStorageProperties properties = new ObjectStorageProperties(
                    false, null, null, null, null, null, false,
                    Duration.ofSeconds(3), Duration.ofSeconds(10), Duration.ofMinutes(5), 0);

            assertThat(VALIDATOR.validate(properties)).hasSize(1);
        }

        @Test
        void rejectsZeroConnectTimeout() {
            assertThat(messages(timeouts(Duration.ZERO, Duration.ofSeconds(10), Duration.ofMinutes(5))))
                    .hasSize(1);
        }

        @Test
        void rejectsNegativeReadTimeout() {
            assertThat(messages(timeouts(Duration.ofSeconds(3), Duration.ofSeconds(-1), Duration.ofMinutes(5))))
                    .hasSize(1);
        }

        @Test
        void rejectsPresignTtlShorterThanOneSecond() {
            assertThat(messages(timeouts(Duration.ofSeconds(3), Duration.ofSeconds(10), Duration.ofMillis(500))))
                    .hasSize(1);
        }

        @Test
        void rejectsPresignTtlLongerThanSevenDays() {
            assertThat(messages(timeouts(Duration.ofSeconds(3), Duration.ofSeconds(10), Duration.ofDays(8))))
                    .hasSize(1);
        }

        @Test
        void acceptsPresignTtlOfSevenDays() {
            assertThat(messages(timeouts(Duration.ofSeconds(3), Duration.ofSeconds(10), Duration.ofDays(7))))
                    .isEmpty();
        }

        private ObjectStorageProperties timeouts(Duration connect, Duration read, Duration ttl) {
            return new ObjectStorageProperties(
                    false, null, null, null, null, null, false, connect, read, ttl, 2_097_152L);
        }
    }

    @Test
    void toStringDoesNotExposeCredentials() {
        ObjectStorageProperties properties =
                with(true, "http://localhost:9000", "us-east-1", "bucket", "AKIA-SECRET-ID", "very-secret-value");

        assertThat(properties.toString())
                .doesNotContain("AKIA-SECRET-ID")
                .doesNotContain("very-secret-value")
                .contains("enabled=true");
    }
}
