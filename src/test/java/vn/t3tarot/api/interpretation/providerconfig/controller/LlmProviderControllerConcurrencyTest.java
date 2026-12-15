package vn.t3tarot.api.interpretation.providerconfig.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.interpretation.providerconfig.LlmProviderIntegrationTest;

class LlmProviderControllerConcurrencyTest extends LlmProviderIntegrationTest {

    private static final int PARALLEL_ADMINS = 10;

    private record Attempt(UUID adminId, UUID key, String body) {
    }

    private List<MvcResult> race(List<Attempt> attempts) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(attempts.size());
        try {
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (Attempt attempt : attempts) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return mockMvc.perform(put("/admin/llm-providers/openai")
                                    .header(HttpHeaders.AUTHORIZATION, adminBearer(attempt.adminId()))
                                    .header(IdempotencyKey.HEADER_NAME, attempt.key().toString())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(attempt.body()))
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

    private static long countWithStatus(List<MvcResult> results, int status) {
        return results.stream().filter(result -> result.getResponse().getStatus() == status).count();
    }

    @Test
    void appliesExactlyOneOfTwoAdminsEditingTheSameRevision() throws Exception {
        UUID adminA = UUID.randomUUID();
        UUID adminB = UUID.randomUUID();
        Attempt enable = new Attempt(adminA, UUID.randomUUID(), enableOpenAiBody(1));
        Attempt retune = new Attempt(
                adminB, UUID.randomUUID(), putBody(false, "gpt-6-luna", 40000, 2048, 1, "LLM_OPENAI_API_KEY", 1));

        List<MvcResult> results = race(List.of(enable, retune));

        assertThat(countWithStatus(results, 200)).isEqualTo(1);
        assertThat(countWithStatus(results, 409)).isEqualTo(1);
        assertThat(revisionOf("openai")).isEqualTo(2);
        assertThat(auditCountOf(adminA) + auditCountOf(adminB)).isEqualTo(1);
        UUID winner = auditCountOf(adminA) == 1 ? adminA : adminB;
        assertThat(scalar(UUID.class, "SELECT updated_by FROM llm_provider_config WHERE code = ?", "openai"))
                .isEqualTo(winner);
        boolean enableWon = winner.equals(adminA);
        assertThat(isEnabled("openai")).isEqualTo(enableWon);
        assertThat(scalar(Integer.class, "SELECT timeout_ms FROM llm_provider_config WHERE code = ?", "openai"))
                .isEqualTo(enableWon ? 25000 : 40000);
    }

    @Test
    void appliesExactlyOneWhenTenAdminsEditTheSameRevision() throws Exception {
        List<Attempt> attempts = new ArrayList<>();
        for (int index = 0; index < PARALLEL_ADMINS; index++) {
            attempts.add(new Attempt(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    putBody(true, "gpt-6-luna", 25000 + index, 4096, 1, "LLM_OPENAI_API_KEY", 1)));
        }

        List<MvcResult> results = race(attempts);

        assertThat(countWithStatus(results, 200)).isEqualTo(1);
        assertThat(countWithStatus(results, 409)).isEqualTo(PARALLEL_ADMINS - 1);
        assertThat(revisionOf("openai")).isEqualTo(2);
        long audited = attempts.stream().mapToLong(attempt -> auditCountOf(attempt.adminId())).sum();
        assertThat(audited).isEqualTo(1);
    }

    @Test
    void appliesOnceWhenTheSameRequestIsSentTwiceWithTheSameKeyAtTheSameTime() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID key = UUID.randomUUID();
        Attempt attempt = new Attempt(adminId, key, enableOpenAiBody(1));

        List<MvcResult> results = race(List.of(attempt, attempt));

        assertThat(countWithStatus(results, 200)).isEqualTo(2);
        assertThat(revisionOf("openai")).isEqualTo(2);
        assertThat(auditCountOf(adminId)).isEqualTo(1);
    }
}
