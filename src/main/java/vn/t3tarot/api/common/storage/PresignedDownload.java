package vn.t3tarot.api.common.storage;

import java.net.URI;
import java.time.Instant;

public record PresignedDownload(URI url, Instant expiresAt) {

    @Override
    public String toString() {
        return "PresignedDownload[expiresAt=" + expiresAt + "]";
    }
}
