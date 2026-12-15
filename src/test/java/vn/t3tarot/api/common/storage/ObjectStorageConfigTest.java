package vn.t3tarot.api.common.storage;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class ObjectStorageConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ObjectStorageConfig.class)
            .withBean(MeterRegistry.class, SimpleMeterRegistry::new);

    private static String[] validProperties() {
        return new String[] {
            "t3tarot.storage.enabled=true",
            "t3tarot.storage.region=ap-southeast-1",
            "t3tarot.storage.bucket=bucket-a",
            "t3tarot.storage.access-key=AKIA-TEST-ACCESS-ID",
            "t3tarot.storage.secret-key=test-secret-value-123"
        };
    }

    @Test
    void registersNoStorageBeansWhenPropertyIsAbsent() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(ObjectStorage.class);
            assertThat(context).doesNotHaveBean(S3Client.class);
            assertThat(context).doesNotHaveBean(S3Presigner.class);
            assertThat(context).doesNotHaveBean(ObjectStorageProperties.class);
        });
    }

    @Test
    void registersNoStorageBeansWhenDisabledEvenWithPartialConfiguration() {
        runner.withPropertyValues("t3tarot.storage.enabled=false", "t3tarot.storage.bucket=bucket-a")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(ObjectStorage.class);
                });
    }

    @Test
    void registersStorageBeansWhenEnabledWithValidConfiguration() {
        runner.withPropertyValues(validProperties()).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(ObjectStorage.class);
            assertThat(context).hasSingleBean(S3Client.class);
            assertThat(context).hasSingleBean(S3Presigner.class);
            ObjectStorageProperties properties = context.getBean(ObjectStorageProperties.class);
            assertThat(properties.maxObjectBytes()).isEqualTo(2_097_152L);
            assertThat(properties.presignTtl()).hasMinutes(5);
            assertThat(properties.pathStyleAccess()).isFalse();
        });
    }

    @Test
    void bindsOptionalSettings() {
        runner.withPropertyValues(validProperties())
                .withPropertyValues(
                        "t3tarot.storage.endpoint=http://localhost:9000",
                        "t3tarot.storage.path-style-access=true",
                        "t3tarot.storage.presign-ttl=90s",
                        "t3tarot.storage.max-object-bytes=1024")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    ObjectStorageProperties properties = context.getBean(ObjectStorageProperties.class);
                    assertThat(properties.endpoint()).isEqualTo("http://localhost:9000");
                    assertThat(properties.pathStyleAccess()).isTrue();
                    assertThat(properties.presignTtl()).hasSeconds(90);
                    assertThat(properties.maxObjectBytes()).isEqualTo(1024L);
                });
    }

    @Test
    void failsStartupWithClearMessageWhenEnabledWithoutBucket() {
        runner.withPropertyValues(
                        "t3tarot.storage.enabled=true",
                        "t3tarot.storage.region=ap-southeast-1",
                        "t3tarot.storage.access-key=AKIA-TEST-ACCESS-ID",
                        "t3tarot.storage.secret-key=test-secret-value-123")
                .run(context -> {
                    assertThat(context).hasFailed();
                    String failure = allMessages(context.getStartupFailure());
                    assertThat(failure)
                            .contains("t3tarot.storage.bucket is required")
                            .doesNotContain("AKIA-TEST-ACCESS-ID")
                            .doesNotContain("test-secret-value-123");
                });
    }

    @Test
    void failsStartupWhenEnabledWithoutCredentials() {
        runner.withPropertyValues(
                        "t3tarot.storage.enabled=true",
                        "t3tarot.storage.region=ap-southeast-1",
                        "t3tarot.storage.bucket=bucket-a")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(allMessages(context.getStartupFailure()))
                            .contains("t3tarot.storage.access-key and t3tarot.storage.secret-key are required");
                });
    }

    private static String allMessages(Throwable failure) {
        StringBuilder messages = new StringBuilder();
        for (Throwable current = failure; current != null; current = current.getCause()) {
            messages.append(current.getMessage()).append('\n');
        }
        return messages.toString();
    }
}
