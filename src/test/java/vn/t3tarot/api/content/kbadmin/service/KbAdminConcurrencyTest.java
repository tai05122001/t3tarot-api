package vn.t3tarot.api.content.kbadmin.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.content.kbadmin.KbAdminIntegrationTest;
import vn.t3tarot.api.content.kbadmin.entity.BulkSelection;
import vn.t3tarot.api.content.kbadmin.entity.MeaningFilter;
import vn.t3tarot.api.content.shared.enumeration.ContentErrorCode;

class KbAdminConcurrencyTest extends KbAdminIntegrationTest {

    private static final int THREADS = 10;
    private static final UUID SECOND_ADMIN_ID = UUID.fromString("7c1e2d3f-4a5b-4c6d-8e9f-a0b1c2d3e4f5");

    @Autowired
    private KbAdminFacade facade;

    private static IdempotencyKey newKey() {
        return new IdempotencyKey(UUID.randomUUID());
    }

    private static <T> List<Object> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    go.await();
                    try {
                        return task.call();
                    } catch (ApiException ex) {
                        return ex;
                    }
                }));
            }
            ready.await();
            go.countDown();
            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : futures) {
                try {
                    outcomes.add(future.get());
                } catch (ExecutionException ex) {
                    throw new IllegalStateException("task failed unexpectedly", ex.getCause());
                }
            }
            return outcomes;
        } finally {
            executor.shutdownNow();
        }
    }

    private static List<String> failureCodes(List<Object> outcomes) {
        return outcomes.stream()
                .filter(ApiException.class::isInstance)
                .map(outcome -> ((ApiException) outcome).getErrorCode().code())
                .toList();
    }

    private static long successCount(List<Object> outcomes) {
        return outcomes.stream().filter(outcome -> !(outcome instanceof ApiException)).count();
    }

    @Test
    void onlyOneOfManyConcurrentApprovalsOfTheSameMeaningWins() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "DRAFT");
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int index = 0; index < THREADS; index++) {
            UUID actor = index % 2 == 0 ? ADMIN_ID : SECOND_ADMIN_ID;
            tasks.add(() -> facade.approve(versionId, meaningId, false, null, actor, newKey()));
        }

        List<Object> outcomes = runTogether(tasks);

        assertThat(successCount(outcomes)).isEqualTo(1);
        assertThat(failureCodes(outcomes))
                .hasSize(THREADS - 1)
                .containsOnly(ContentErrorCode.CARD_MEANING_INVALID_TRANSITION.code());
        assertThat(meaningStatus(meaningId)).isEqualTo("REVIEWED");
        Integer audits = scalar(
                Integer.class,
                "SELECT count(*) FROM audit_log WHERE action = 'KB_MEANING_REVIEWED' AND entity_id = ?",
                String.valueOf(meaningId));
        assertThat(audits).isEqualTo(1);
    }

    @Test
    void overlappingBulkApprovalsNeverApproveTheSameMeaningTwice() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "DRAFT");
        BulkSelection everything = BulkSelection.of(null, new MeaningFilter(null, null, null, null));
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int index = 0; index < 4; index++) {
            tasks.add(() -> facade.approveInBulk(versionId, everything, false, null, ADMIN_ID, newKey()));
        }

        List<Object> outcomes = runTogether(tasks);

        assertThat(failureCodes(outcomes)).isEmpty();
        int approved = meaningCount(versionId, "REVIEWED");
        assertThat(approved).isLessThanOrEqualTo(4 * 50);
        Integer auditedRows = scalar(
                Integer.class,
                "SELECT count(DISTINCT entity_id) FROM audit_log WHERE action = 'KB_MEANING_REVIEWED'"
                        + " AND actor_id = ? AND details ->> 'versionId' = ?",
                ADMIN_ID.toString(),
                String.valueOf(versionId));
        Integer auditedTotal = scalar(
                Integer.class,
                "SELECT count(*) FROM audit_log WHERE action = 'KB_MEANING_REVIEWED'"
                        + " AND actor_id = ? AND details ->> 'versionId' = ?",
                ADMIN_ID.toString(),
                String.valueOf(versionId));
        assertThat(auditedRows).isEqualTo(approved);
        assertThat(auditedTotal).isEqualTo(approved);
    }

    @Test
    void concurrentActivationsLeaveExactlyOneActiveVersion() throws Exception {
        int first = createVersion("DRAFT");
        seedMeanings(first, "GENERAL", "PUBLISHED");
        int second = createVersion("DRAFT");
        seedMeanings(second, "GENERAL", "PUBLISHED");
        List<Callable<Object>> tasks = List.of(
                () -> facade.activate(first, ADMIN_ID, newKey()),
                () -> facade.activate(second, SECOND_ADMIN_ID, newKey()));

        List<Object> outcomes = runTogether(tasks);

        assertThat(successCount(outcomes)).isGreaterThanOrEqualTo(1);
        assertThat(failureCodes(outcomes))
                .allMatch(code -> code.equals(ContentErrorCode.CONTENT_VERSION_ACTIVATION_CONFLICT.code()));
        assertThat(scalar(Integer.class, "SELECT count(*) FROM content_version WHERE status = 'ACTIVE'"))
                .isEqualTo(1);
        assertThat(scalar(
                        Integer.class,
                        "SELECT count(*) FROM content_version WHERE id IN (?, ?) AND status = 'DRAFT'",
                        first,
                        second))
                .isEqualTo((int) (2 - successCount(outcomes)));
    }

    @Test
    void activationAndApprovalOfTheSameVersionNeverBothSucceed() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");
        jdbcClient.sql("UPDATE card_meaning SET status = 'DRAFT', reviewed_by = NULL, reviewed_at = NULL,"
                        + " published_at = NULL WHERE id = :id")
                .param("id", meaningId)
                .update();
        List<Callable<Object>> tasks = List.of(
                () -> facade.approve(versionId, meaningId, true, null, ADMIN_ID, newKey()),
                () -> facade.activate(versionId, SECOND_ADMIN_ID, newKey()));

        List<Object> outcomes = runTogether(tasks);

        String finalVersionStatus = versionStatus(versionId);
        if ("ACTIVE".equals(finalVersionStatus)) {
            assertThat(meaningStatus(meaningId)).isEqualTo("PUBLISHED");
        } else {
            assertThat(failureCodes(outcomes)).contains(ContentErrorCode.CONTENT_VERSION_INCOMPLETE.code());
        }
    }
}
