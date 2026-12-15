package vn.t3tarot.api.common.storage;

import io.micrometer.core.instrument.MeterRegistry;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.retry.AwsRetryStrategy;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "t3tarot.storage", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ObjectStorageProperties.class)
class ObjectStorageConfig {

    private static final int MAX_ATTEMPTS = 2;

    @Bean
    S3Client s3Client(ObjectStorageProperties properties) {
        Duration attemptTimeout = properties.connectTimeout().plus(properties.readTimeout());
        var builder = S3Client.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(credentials(properties))
                .serviceConfiguration(serviceConfiguration(properties))
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(properties.connectTimeout())
                        .socketTimeout(properties.readTimeout()))
                .overrideConfiguration(override -> override
                        .apiCallAttemptTimeout(attemptTimeout)
                        .apiCallTimeout(attemptTimeout.multipliedBy(MAX_ATTEMPTS))
                        .retryStrategy(AwsRetryStrategy.standardRetryStrategy()
                                .toBuilder()
                                .maxAttempts(MAX_ATTEMPTS)
                                .build()));
        endpoint(properties).ifPresent(builder::endpointOverride);
        return builder.build();
    }

    @Bean
    S3Presigner s3Presigner(ObjectStorageProperties properties) {
        var builder = S3Presigner.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(credentials(properties))
                .serviceConfiguration(serviceConfiguration(properties));
        endpoint(properties).ifPresent(builder::endpointOverride);
        return builder.build();
    }

    @Bean
    ObjectStorage objectStorage(
            S3Client s3Client, S3Presigner s3Presigner, ObjectStorageProperties properties, MeterRegistry registry) {
        return new ObjectStorage(s3Client, s3Presigner, properties, registry);
    }

    private static StaticCredentialsProvider credentials(ObjectStorageProperties properties) {
        return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
    }

    private static S3Configuration serviceConfiguration(ObjectStorageProperties properties) {
        return S3Configuration.builder()
                .pathStyleAccessEnabled(properties.pathStyleAccess())
                .build();
    }

    private static Optional<URI> endpoint(ObjectStorageProperties properties) {
        String endpoint = properties.endpoint();
        if (endpoint == null || endpoint.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(URI.create(endpoint.trim()));
    }
}
