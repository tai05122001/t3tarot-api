package vn.t3tarot.api.reading.spread.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.credit.CreditIntegrationTest;
import vn.t3tarot.api.credit.RaceRunner;
import vn.t3tarot.api.credit.RaceRunner.Attempt;

class SpreadReadingControllerConcurrencyTest extends CreditIntegrationTest {

    private static final int PARALLEL_REQUESTS = 20;
    private static final String ONE_CARD_BODY =
            "{\"spreadType\":\"ONE_CARD\",\"topic\":\"LOVE\",\"horizon\":\"ONE_MONTH\","
                    + "\"question\":\"Placeholder question\",\"questionLimit\":1,\"picked\":[7]}";
    private static final String THREE_CARD_BODY =
            "{\"spreadType\":\"THREE_CARD\",\"topic\":\"LOVE\",\"horizon\":\"ONE_MONTH\","
                    + "\"question\":\"Placeholder question\",\"questionLimit\":1,\"picked\":[7,8,9]}";

    @BeforeEach
    void provideContent() {
        ensureActiveContent();
    }

    private List<Attempt<MvcResult>> race(UUID userId, String body, Supplier<UUID> keys, int requests)
            throws InterruptedException {
        List<Callable<MvcResult>> tasks = new ArrayList<>();
        for (int index = 0; index < requests; index++) {
            UUID key = keys.get();
            tasks.add(() -> mockMvc.perform(post("/readings")
                            .header(HttpHeaders.AUTHORIZATION, bearerFor(userId))
                            .header(IdempotencyKey.HEADER_NAME, key.toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andReturn());
        }
        return RaceRunner.race(tasks);
    }

    private static long countStatus(List<Attempt<MvcResult>> attempts, int httpStatus) {
        return attempts.stream()
                .filter(Attempt::succeeded)
                .filter(attempt -> attempt.value().getResponse().getStatus() == httpStatus)
                .count();
    }

    private void fundWallet(UUID userId, long free, long paid) throws Exception {
        mockMvc.perform(get("/credits/wallet").header(HttpHeaders.AUTHORIZATION, bearerFor(userId)))
                .andExpect(status().isOk());
        setBalances(userId, free, paid);
    }

    private int readingCount(UUID userId) {
        return scalar(Integer.class, "SELECT count(*) FROM reading WHERE user_id = ?", userId);
    }

    private long ledgerSum(UUID userId) {
        return scalar(Long.class, "SELECT COALESCE(sum(amount), 0) FROM credit_ledger WHERE user_id = ?", userId);
    }

    private void assertLedgerMatchesBalance(UUID userId) {
        assertThat(ledgerSum(userId)).isEqualTo(freeBalanceOf(userId) + paidBalanceOf(userId));
    }

    private void assertAllReplaysShowTheSameReading(List<Attempt<MvcResult>> attempts) throws Exception {
        List<String> signatures = new ArrayList<>();
        for (Attempt<MvcResult> attempt : attempts) {
            String body = attempt.value().getResponse().getContentAsString();
            signatures.add(JsonPath.read(body, "$.readingId") + "/" + JsonPath.read(body, "$.cards[*].id") + "/"
                    + JsonPath.read(body, "$.cards[*].isReversed") + "/" + JsonPath.read(body, "$.balance"));
        }
        assertThat(signatures).hasSize(attempts.size()).containsOnly(signatures.get(0));
    }

    @Test
    void createsAndChargesExactlyOnceWhenTwentyRequestsRaceWithTheSameKey() throws Exception {
        UUID userId = createUser();
        UUID sharedKey = UUID.randomUUID();

        List<Attempt<MvcResult>> attempts = race(userId, ONE_CARD_BODY, () -> sharedKey, PARALLEL_REQUESTS);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(countStatus(attempts, 201)).isEqualTo(1);
        assertThat(countStatus(attempts, 200)).isEqualTo(PARALLEL_REQUESTS - 1);
        assertAllReplaysShowTheSameReading(attempts);
        assertThat(readingCount(userId)).isEqualTo(1);
        assertThat(scalar(
                        Integer.class,
                        "SELECT count(*) FROM reading_card rc JOIN reading r ON r.id = rc.reading_id WHERE r.user_id = ?",
                        userId))
                .isEqualTo(1);
        assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT - 10);
        assertThat(scalar(Integer.class, "SELECT count(*) FROM audit_log WHERE actor_id = ?", userId.toString()))
                .isEqualTo(1);
        assertLedgerMatchesBalance(userId);
    }

    @Test
    void stillCreatesTheReadingOnceWhenTheSameKeyRacesOnAWalletThatPaysExactlyOne() throws Exception {
        UUID userId = createUser();
        fundWallet(userId, 10, 0);
        UUID sharedKey = UUID.randomUUID();

        List<Attempt<MvcResult>> attempts = race(userId, ONE_CARD_BODY, () -> sharedKey, PARALLEL_REQUESTS);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(countStatus(attempts, 201)).isEqualTo(1);
        assertThat(countStatus(attempts, 200)).isEqualTo(PARALLEL_REQUESTS - 1);
        assertThat(readingCount(userId)).isEqualTo(1);
        assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
        assertThat(freeBalanceOf(userId)).isZero();
    }

    @Test
    void letsOnlyOneRequestSucceedWhenTwentyKeysRaceForAWalletThatPaysExactlyOne() throws Exception {
        UUID userId = createUser();
        fundWallet(userId, 10, 0);

        List<Attempt<MvcResult>> attempts = race(userId, ONE_CARD_BODY, UUID::randomUUID, PARALLEL_REQUESTS);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(countStatus(attempts, 201)).isEqualTo(1);
        assertThat(countStatus(attempts, 402)).isEqualTo(PARALLEL_REQUESTS - 1);
        assertThat(readingCount(userId)).isEqualTo(1);
        assertThat(scalar(
                        Integer.class,
                        "SELECT count(*) FROM reading_card rc JOIN reading r ON r.id = rc.reading_id WHERE r.user_id = ?",
                        userId))
                .isEqualTo(1);
        assertThat(scalar(
                        Integer.class,
                        "SELECT count(*) FROM reading_content rc JOIN reading r ON r.id = rc.reading_id"
                                + " WHERE r.user_id = ?",
                        userId))
                .isEqualTo(1);
        assertThat(countLedger(userId, "DEBIT")).isEqualTo(1);
        assertThat(freeBalanceOf(userId)).isZero();
        assertThat(paidBalanceOf(userId)).isZero();
    }

    @Test
    void neverOverspendsWhenTwentyKeysRaceForAFreshWalletThatPaysFive() throws Exception {
        UUID userId = createUser();

        List<Attempt<MvcResult>> attempts = race(userId, ONE_CARD_BODY, UUID::randomUUID, PARALLEL_REQUESTS);

        long paid = GRANT / 10;
        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(countStatus(attempts, 201)).isEqualTo(paid);
        assertThat(countStatus(attempts, 402)).isEqualTo(PARALLEL_REQUESTS - paid);
        assertThat(readingCount(userId)).isEqualTo((int) paid);
        assertThat(countLedger(userId, "DEBIT")).isEqualTo(paid);
        assertThat(countLedger(userId, "GRANT")).isEqualTo(1);
        assertThat(freeBalanceOf(userId)).isZero();
        assertLedgerMatchesBalance(userId);
    }

    @Test
    void neverOverspendsWhenPricierSpreadsRaceAndTheRemainderIsTooSmall() throws Exception {
        UUID userId = createUser();

        List<Attempt<MvcResult>> attempts = race(userId, THREE_CARD_BODY, UUID::randomUUID, 10);

        assertThat(attempts).allMatch(Attempt::succeeded);
        assertThat(countStatus(attempts, 201)).isEqualTo(3);
        assertThat(countStatus(attempts, 402)).isEqualTo(7);
        assertThat(readingCount(userId)).isEqualTo(3);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT - 45);
        assertLedgerMatchesBalance(userId);
    }

    @Test
    void keepsRacingUsersIndependentOfEachOther() throws Exception {
        UUID userA = createUser();
        UUID userB = createUser();
        UUID sharedKey = UUID.randomUUID();

        List<Attempt<MvcResult>> forA = race(userA, ONE_CARD_BODY, () -> sharedKey, 10);
        List<Attempt<MvcResult>> forB = race(userB, ONE_CARD_BODY, () -> sharedKey, 10);

        assertThat(countStatus(forA, 201)).isEqualTo(1);
        assertThat(countStatus(forB, 201)).isEqualTo(1);
        assertThat(readingCount(userA)).isEqualTo(1);
        assertThat(readingCount(userB)).isEqualTo(1);
        assertThat(freeBalanceOf(userA)).isEqualTo(GRANT - 10);
        assertThat(freeBalanceOf(userB)).isEqualTo(GRANT - 10);
    }
}
