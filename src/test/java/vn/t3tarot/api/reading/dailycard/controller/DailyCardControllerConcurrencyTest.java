package vn.t3tarot.api.reading.dailycard.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;

class DailyCardControllerConcurrencyTest extends ApiIntegrationTest {

    private static final int PARALLEL_REQUESTS = 20;

    @BeforeEach
    void provideContent() {
        ensureActiveContent();
    }

    private List<MvcResult> raceTwentyRequests(UUID userId, Supplier<UUID> keys) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(PARALLEL_REQUESTS);
        try {
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (int index = 0; index < PARALLEL_REQUESTS; index++) {
                UUID key = keys.get();
                futures.add(executor.submit(() -> {
                    start.await();
                    return mockMvc.perform(post("/readings/daily")
                                    .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                                    .header(IdempotencyKey.HEADER_NAME, key.toString()))
                            .andReturn();
                }));
            }
            start.countDown();
            List<MvcResult> results = new ArrayList<>();
            for (Future<MvcResult> future : futures) {
                results.add(future.get());
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private void assertOneReadingAndOneCardForEveryone(UUID userId, List<MvcResult> results) throws Exception {
        long created = results.stream().filter(result -> result.getResponse().getStatus() == 201).count();
        long replayed = results.stream().filter(result -> result.getResponse().getStatus() == 200).count();
        assertThat(created).isEqualTo(1);
        assertThat(replayed).isEqualTo(PARALLEL_REQUESTS - 1);

        List<String> cards = new ArrayList<>();
        for (MvcResult result : results) {
            String body = result.getResponse().getContentAsString();
            cards.add(JsonPath.read(body, "$.readingId") + "/" + JsonPath.read(body, "$.card.id") + "/"
                    + JsonPath.read(body, "$.card.isReversed"));
        }
        assertThat(cards).hasSize(PARALLEL_REQUESTS).containsOnly(cards.get(0));

        assertThat(scalar(Integer.class, "SELECT count(*) FROM reading WHERE user_id = ?", userId)).isEqualTo(1);
        assertThat(scalar(
                        Integer.class,
                        "SELECT count(*) FROM reading_card rc JOIN reading r ON r.id = rc.reading_id WHERE r.user_id = ?",
                        userId))
                .isEqualTo(1);
        assertThat(scalar(Integer.class, "SELECT count(*) FROM audit_log WHERE actor_id = ?", userId.toString()))
                .isEqualTo(1);
    }

    @Test
    void createsExactlyOneReadingWhenTwentyRequestsRaceWithDifferentKeys() throws Exception {
        UUID userId = createUser();

        List<MvcResult> results = raceTwentyRequests(userId, UUID::randomUUID);

        assertOneReadingAndOneCardForEveryone(userId, results);
    }

    @Test
    void createsExactlyOneReadingWhenTwentyRequestsRaceWithTheSameKey() throws Exception {
        UUID userId = createUser();
        UUID sharedKey = UUID.randomUUID();

        List<MvcResult> results = raceTwentyRequests(userId, () -> sharedKey);

        assertOneReadingAndOneCardForEveryone(userId, results);
    }

    @Test
    void keepsRacingUsersIndependentOfEachOther() throws Exception {
        UUID userA = createUser();
        UUID userB = createUser();

        List<MvcResult> resultsA = raceTwentyRequests(userA, UUID::randomUUID);
        List<MvcResult> resultsB = raceTwentyRequests(userB, UUID::randomUUID);

        assertOneReadingAndOneCardForEveryone(userA, resultsA);
        assertOneReadingAndOneCardForEveryone(userB, resultsB);
    }
}
