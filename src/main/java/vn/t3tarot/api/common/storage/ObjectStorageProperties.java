package vn.t3tarot.api.common.storage;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("t3tarot.storage")
public record ObjectStorageProperties(
        @DefaultValue("false") boolean enabled,
        String endpoint,
        String region,
        String bucket,
        String accessKey,
        String secretKey,
        @DefaultValue("false") boolean pathStyleAccess,
        @NotNull @DefaultValue("3s") Duration connectTimeout,
        @NotNull @DefaultValue("10s") Duration readTimeout,
        @NotNull @DefaultValue("5m") Duration presignTtl,
        @Positive @DefaultValue("2097152") long maxObjectBytes) {

    public static final Duration MIN_PRESIGN_TTL = Duration.ofSeconds(1);
    public static final Duration MAX_PRESIGN_TTL = Duration.ofDays(7);

    @AssertTrue(message = "t3tarot.storage.bucket is required when t3tarot.storage.enabled=true")
    boolean isBucketPresentWhenEnabled() {
        return !enabled || hasText(bucket);
    }

    @AssertTrue(message = "t3tarot.storage.region is required when t3tarot.storage.enabled=true")
    boolean isRegionPresentWhenEnabled() {
        return !enabled || hasText(region);
    }

    @AssertTrue(message = "t3tarot.storage.access-key and t3tarot.storage.secret-key are required"
            + " when t3tarot.storage.enabled=true")
    boolean isCredentialsPresentWhenEnabled() {
        return !enabled || (hasText(accessKey) && hasText(secretKey));
    }

    @AssertTrue(message = "t3tarot.storage.endpoint must be an absolute http or https URL when set")
    boolean isEndpointValid() {
        if (!hasText(endpoint)) {
            return true;
        }
        try {
            URI uri = URI.create(endpoint.trim());
            String scheme = uri.getScheme();
            return uri.getHost() != null && ("http".equals(scheme) || "https".equals(scheme));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @AssertTrue(message = "t3tarot.storage timeouts must be positive and presign-ttl must be between 1s and 7d")
    boolean isDurationsValid() {
        return isPositive(connectTimeout)
                && isPositive(readTimeout)
                && presignTtl != null
                && presignTtl.compareTo(MIN_PRESIGN_TTL) >= 0
                && presignTtl.compareTo(MAX_PRESIGN_TTL) <= 0;
    }

    @Override
    public String toString() {
        return "ObjectStorageProperties[enabled=" + enabled
                + ", pathStyleAccess=" + pathStyleAccess
                + ", connectTimeout=" + connectTimeout
                + ", readTimeout=" + readTimeout
                + ", presignTtl=" + presignTtl
                + ", maxObjectBytes=" + maxObjectBytes + "]";
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean isPositive(Duration duration) {
        return duration != null && !duration.isNegative() && !duration.isZero();
    }
}
