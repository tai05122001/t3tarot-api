package vn.t3tarot.api.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;

class ObjectStorageFailureTest {

    private static final ObjectKey KEY = ObjectKey.of("uploads/file-1.png");
    private static final Duration SHORT = Duration.ofMillis(400);
    private static final Duration HARD_LIMIT = Duration.ofSeconds(20);

    private SimpleMeterRegistry registry;
    private HttpServer stubServer;
    private ServerSocket silentServer;
    private final List<Socket> heldConnections = new CopyOnWriteArrayList<>();
    private final AtomicInteger stubStatus = new AtomicInteger(404);
    private final AtomicInteger stubRequests = new AtomicInteger();

    @BeforeEach
    void setUp() throws IOException {
        registry = new SimpleMeterRegistry();
        stubServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        stubServer.createContext("/", exchange -> {
            stubRequests.incrementAndGet();
            exchange.sendResponseHeaders(stubStatus.get(), -1);
            exchange.close();
        });
        stubServer.start();
        silentServer = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread acceptor = new Thread(this::acceptAndHold, "silent-server-acceptor");
        acceptor.setDaemon(true);
        acceptor.start();
    }

    private void acceptAndHold() {
        while (!silentServer.isClosed()) {
            try {
                heldConnections.add(silentServer.accept());
            } catch (IOException e) {
                return;
            }
        }
    }

    @AfterEach
    void tearDown() throws IOException {
        stubServer.stop(0);
        silentServer.close();
        for (Socket held : heldConnections) {
            held.close();
        }
        registry.close();
    }

    private ObjectStorage storageFor(String endpoint) {
        return StorageTestSupport.storage(
                StorageTestSupport.properties(endpoint, Duration.ofMinutes(5), SHORT, SHORT), registry);
    }

    private String stubEndpoint() {
        return "http://127.0.0.1:" + stubServer.getAddress().getPort();
    }

    private double errors(String operation, String reason) {
        return registry.get(ObjectStorage.ERROR_METRIC)
                .tag(ObjectStorage.OPERATION_TAG, operation)
                .tag(ObjectStorage.REASON_TAG, reason)
                .counter()
                .count();
    }

    @Test
    void headReturnsEmptyWhenObjectIsMissing() {
        stubStatus.set(404);

        assertThat(storageFor(stubEndpoint()).head(KEY)).isEmpty();
        assertThat(registry.find(ObjectStorage.ERROR_METRIC).counters()).isEmpty();
    }

    @Test
    void headFailsWithUnavailableCodeWhenServerRejectsRequest() {
        stubStatus.set(403);
        ObjectStorage storage = storageFor(stubEndpoint());

        assertThatThrownBy(() -> storage.head(KEY))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.SERVICE_UNAVAILABLE));
        assertThat(errors("head", "unavailable")).isEqualTo(1.0);
    }

    @Test
    void deleteFailsWithUnavailableCodeWhenServerFails() {
        stubStatus.set(500);
        ObjectStorage storage = storageFor(stubEndpoint());

        assertThatThrownBy(() -> storage.delete(KEY))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.SERVICE_UNAVAILABLE));
        assertThat(errors("delete", "unavailable")).isEqualTo(1.0);
        assertThat(stubRequests.get()).isBetween(1, 2);
    }

    @Test
    void deleteSucceedsWhenServerAnswersNoContent() {
        stubStatus.set(204);

        storageFor(stubEndpoint()).delete(KEY);

        assertThat(registry.find(ObjectStorage.ERROR_METRIC).counters()).isEmpty();
        assertThat(registry.get(ObjectStorage.DURATION_METRIC)
                        .tag(ObjectStorage.OPERATION_TAG, "delete")
                        .timer()
                        .count())
                .isEqualTo(1L);
    }

    @Test
    void headFailsWithUnavailableCodeWhenEndpointRefusesConnection() throws IOException {
        int closedPort;
        try (ServerSocket probe = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = probe.getLocalPort();
        }
        ObjectStorage storage = storageFor("http://127.0.0.1:" + closedPort);

        assertTimeoutPreemptively(HARD_LIMIT, () -> assertThatThrownBy(() -> storage.head(KEY))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.SERVICE_UNAVAILABLE)));
        assertThat(errors("head", "unavailable")).isEqualTo(1.0);
    }

    @Test
    void headFailsWithTimeoutCodeWithinBoundedTimeWhenEndpointNeverAnswers() {
        ObjectStorage storage = storageFor("http://127.0.0.1:" + silentServer.getLocalPort());

        assertTimeoutPreemptively(HARD_LIMIT, () -> assertThatThrownBy(() -> storage.head(KEY))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.UPSTREAM_TIMEOUT)));
        assertThat(errors("head", "timeout")).isEqualTo(1.0);
    }

    @Test
    void deleteFailsWithTimeoutCodeWithinBoundedTimeWhenEndpointNeverAnswers() {
        ObjectStorage storage = storageFor("http://127.0.0.1:" + silentServer.getLocalPort());

        assertTimeoutPreemptively(HARD_LIMIT, () -> assertThatThrownBy(() -> storage.delete(KEY))
                .isInstanceOfSatisfying(
                        ApiException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.UPSTREAM_TIMEOUT)));
        assertThat(errors("delete", "timeout")).isEqualTo(1.0);
    }

    @Test
    void errorMetricHasOnlyOperationAndReasonTags() {
        stubStatus.set(403);
        ObjectStorage storage = storageFor(stubEndpoint());

        assertThatThrownBy(() -> storage.head(KEY)).isInstanceOf(ApiException.class);

        assertThat(registry.get(ObjectStorage.ERROR_METRIC).counter().getId().getTags())
                .extracting(tag -> tag.getKey())
                .containsExactlyInAnyOrder("operation", "reason");
    }
}
