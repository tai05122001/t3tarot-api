package vn.t3tarot.api.common.storage;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

public record PresignedUpload(URI url, String method, Map<String, String> requiredHeaders, Instant expiresAt) {

    public PresignedUpload {
        requiredHeaders = Map.copyOf(requiredHeaders);
    }

    @Override
    public String toString() {
        return "PresignedUpload[method=" + method + ", expiresAt=" + expiresAt + "]";
    }
}
