package vn.t3tarot.api.reading.dailycard.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.reading.dailycard.entity.NewDailyReading;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;

class ReadingHotPathRepositoryConcurrencyTest extends ApiIntegrationTest {

    private static final int PARALLEL_INSERTS = 20;
    private static final Instant DRAWN_AT = Instant.parse("2026-11-21T05:00:00Z");

    @Autowired
    private ReadingHotPathRepository readings;

    @Test
    void onlyOneInsertWinsWhenTwentyInsertsRaceForTheSameUserAndDay() throws Exception {
        assertSingleWinner(UUID::randomUUID);
    }

    @Test
    void onlyOneInsertWinsAndNoneFailsWhenTwentyInsertsRaceWithTheSameKey() throws Exception {
        UUID sharedKey = UUID.randomUUID();

        assertSingleWinner(() -> sharedKey);
    }

    private void assertSingleWinner(Supplier<UUID> keys) throws Exception {
        UUID userId = createUser();
        int contentVersionId = ensureActiveContent();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(PARALLEL_INSERTS);
        try {
            List<Future<Optional<UUID>>> futures = new ArrayList<>();
            for (int index = 0; index < PARALLEL_INSERTS; index++) {
                NewDailyReading reading = new NewDailyReading(
                        UUID.randomUUID(),
                        userId,
                        LocalDate.of(2026, 11, 21),
                        ReversalMode.BLOCKED,
                        "rws",
                        contentVersionId,
                        keys.get(),
                        DRAWN_AT,
                        DRAWN_AT.plusSeconds(7 * 86_400L));
                futures.add(executor.submit(() -> {
                    start.await();
                    return readings.insertDailyIfAbsent(reading);
                }));
            }
            start.countDown();
            long winners = 0;
            for (Future<Optional<UUID>> future : futures) {
                if (future.get().isPresent()) {
                    winners++;
                }
            }

            assertThat(winners).isEqualTo(1);
            assertThat(scalar(Integer.class, "SELECT count(*) FROM reading WHERE user_id = ?", userId))
                    .isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }
}
