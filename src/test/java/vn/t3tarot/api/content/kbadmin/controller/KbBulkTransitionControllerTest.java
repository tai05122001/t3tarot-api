package vn.t3tarot.api.content.kbadmin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.content.kbadmin.KbAdminIntegrationTest;

class KbBulkTransitionControllerTest extends KbAdminIntegrationTest {

    private static final String INVALID_TRANSITION = "error.card_meaning.invalid_transition";
    private static final String INDIVIDUAL_REVIEW = "error.card_meaning.requires_individual_review";
    private static final String NOT_FOUND = "error.resource.not_found";
    private static final long UNKNOWN_ID = 9_000_000_000_000L;
    private static final int SENSITIVE_SEGMENTS = 6;

    private int versionId;

    @BeforeEach
    void provideDraftVersion() {
        versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "DRAFT");
    }

    private String bulkApprove() {
        return meaningsPath(versionId) + "/bulk-approve";
    }

    private String bulkPublish() {
        return meaningsPath(versionId) + "/bulk-publish";
    }

    private static String idsJson(List<Long> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(",", "[", "]"));
    }

    private List<String> skippedCodes(String body, long meaningId) {
        return JsonPath.read(body, "$.skipped[?(@.meaningId == " + meaningId + ")].code");
    }

    @Test
    void approvesSomeAndSkipsTheOthersWithReasonCodesInOneCall() throws Exception {
        long plain = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");
        long alreadyReviewed = meaningId(versionId, PLAIN_CARD_ID, "REVERSED");
        long sensitive = meaningId(versionId, SENSITIVE_CARD_ID, "UPRIGHT");
        postAsAdmin(meaningsPath(versionId) + "/" + alreadyReviewed + "/approve", null).andExpect(status().isOk());

        String body = bodyOf(postAsAdmin(
                        bulkApprove(),
                        "{\"meaningIds\": " + idsJson(List.of(plain, alreadyReviewed, sensitive, UNKNOWN_ID)) + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(1))
                .andExpect(jsonPath("$.updatedIds[0]").value(plain))
                .andExpect(jsonPath("$.skipped.length()").value(3))
                .andExpect(jsonPath("$.hasMore").value(false)));

        assertThat(skippedCodes(body, alreadyReviewed)).containsExactly(INVALID_TRANSITION);
        assertThat(skippedCodes(body, sensitive)).containsExactly(INDIVIDUAL_REVIEW);
        assertThat(skippedCodes(body, UNKNOWN_ID)).containsExactly(NOT_FOUND);
        assertThat(meaningStatus(plain)).isEqualTo("REVIEWED");
        assertThat(meaningStatus(sensitive)).isEqualTo("DRAFT");
        assertThat(auditCount("KB_MEANING_REVIEWED")).isEqualTo(2);
    }

    @Test
    void processesDuplicateIdsOnce() throws Exception {
        long plain = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        postAsAdmin(bulkApprove(), "{\"meaningIds\": " + idsJson(List.of(plain, plain, plain)) + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(1))
                .andExpect(jsonPath("$.skipped.length()").value(0));
    }

    @Test
    void approvesAndPublishesInOneStepWhenPublishIsTrue() throws Exception {
        long plain = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        postAsAdmin(bulkApprove(), "{\"meaningIds\": [" + plain + "], \"publish\": true, \"reviewNote\": \"batch\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(1));

        assertThat(meaningStatus(plain)).isEqualTo("PUBLISHED");
        Integer withNote = scalar(
                Integer.class,
                "SELECT count(*) FROM card_meaning WHERE id = ? AND review_note = 'batch' AND published_at IS NOT NULL"
                        + " AND reviewed_by = ?",
                plain,
                ADMIN_ID.toString());
        assertThat(withNote).isEqualTo(1);
    }

    @Test
    void approvesInBatchesByFilterAndLeavesSensitiveMeaningsForIndividualReview() throws Exception {
        String filterBody = "{\"filter\": {\"topic\": \"GENERAL\"}, \"publish\": true}";
        int updatedTotal = 0;
        boolean hasMore = true;
        int calls = 0;
        while (hasMore && calls < 5) {
            String body = bodyOf(postAsAdmin(bulkApprove(), filterBody)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.skipped.length()").value(SENSITIVE_SEGMENTS))
                    .andExpect(jsonPath("$.skipped[0].code").value(INDIVIDUAL_REVIEW)));
            updatedTotal += JsonPath.<Integer>read(body, "$.updatedCount");
            hasMore = JsonPath.<Boolean>read(body, "$.hasMore");
            calls++;
        }

        assertThat(calls).isEqualTo(3);
        assertThat(updatedTotal).isEqualTo(SEGMENTS_PER_TOPIC - SENSITIVE_SEGMENTS);
        assertThat(meaningCount(versionId, "PUBLISHED")).isEqualTo(SEGMENTS_PER_TOPIC - SENSITIVE_SEGMENTS);
        assertThat(meaningCount(versionId, "DRAFT")).isEqualTo(SENSITIVE_SEGMENTS);
    }

    @Test
    void limitsOneFilterCallToTheBulkMaximum() throws Exception {
        postAsAdmin(bulkApprove(), "{\"filter\": {}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(50))
                .andExpect(jsonPath("$.hasMore").value(true));

        assertThat(meaningCount(versionId, "REVIEWED")).isEqualTo(50);
    }

    @Test
    void narrowsFilterByOrientationAndCard() throws Exception {
        postAsAdmin(bulkApprove(), "{\"filter\": {\"orientation\": \"REVERSED\", \"cardId\": 22}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(1))
                .andExpect(jsonPath("$.hasMore").value(false));

        assertThat(meaningStatus(meaningId(versionId, 22, "REVERSED"))).isEqualTo("REVIEWED");
        assertThat(meaningStatus(meaningId(versionId, 22, "UPRIGHT"))).isEqualTo("DRAFT");
    }

    @Test
    void publishesReviewedMeaningsInBulkAndSkipsDraftOnes() throws Exception {
        long reviewed = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");
        long draft = meaningId(versionId, PLAIN_CARD_ID, "REVERSED");
        postAsAdmin(meaningsPath(versionId) + "/" + reviewed + "/approve", null).andExpect(status().isOk());

        String body = bodyOf(postAsAdmin(bulkPublish(), "{\"meaningIds\": " + idsJson(List.of(reviewed, draft)) + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(1))
                .andExpect(jsonPath("$.updatedIds[0]").value(reviewed)));

        assertThat(skippedCodes(body, draft)).containsExactly(INVALID_TRANSITION);
        assertThat(meaningStatus(reviewed)).isEqualTo("PUBLISHED");
        assertThat(auditCount("KB_MEANING_PUBLISHED")).isEqualTo(1);
    }

    @Test
    void publishesReviewedMeaningsByFilterIncludingSensitiveOnes() throws Exception {
        long sensitive = meaningId(versionId, SENSITIVE_CARD_ID, "UPRIGHT");
        postAsAdmin(meaningsPath(versionId) + "/" + sensitive + "/approve", "{\"reviewNote\": \"seen\"}")
                .andExpect(status().isOk());

        postAsAdmin(bulkPublish(), "{\"filter\": {\"cardId\": 13}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(1))
                .andExpect(jsonPath("$.skipped.length()").value(0))
                .andExpect(jsonPath("$.hasMore").value(false));

        assertThat(meaningStatus(sensitive)).isEqualTo("PUBLISHED");
    }

    @Test
    void rejectsMoreIdsThanTheBulkMaximum() throws Exception {
        List<Long> ids = LongStream.rangeClosed(1, 51).boxed().toList();

        postAsAdmin(bulkApprove(), "{\"meaningIds\": " + idsJson(ids) + "}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"));

        assertThat(meaningCount(versionId, "DRAFT")).isEqualTo(SEGMENTS_PER_TOPIC);
    }

    @Test
    void rejectsSelectionWithBothOrNeitherOfIdsAndFilter() throws Exception {
        long plain = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        postAsAdmin(bulkApprove(), "{\"meaningIds\": [" + plain + "], \"filter\": {}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"));
        postAsAdmin(bulkApprove(), "{}").andExpect(status().isBadRequest());
        postAsAdmin(bulkApprove(), "{\"meaningIds\": []}").andExpect(status().isBadRequest());
        postAsAdmin(bulkPublish(), "{}").andExpect(status().isBadRequest());

        assertThat(meaningStatus(plain)).isEqualTo("DRAFT");
    }

    @Test
    void rejectsNullIdInList() throws Exception {
        postAsAdmin(bulkApprove(), "{\"meaningIds\": [null]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"));
    }

    @Test
    void refusesBulkChangesOnActiveVersion() throws Exception {
        jdbcClient.sql("UPDATE content_version SET status = 'ACTIVE', activated_at = now() WHERE id = :id")
                .param("id", versionId)
                .update();

        postAsAdmin(bulkApprove(), "{\"filter\": {}}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.content_version.not_editable"));

        assertThat(meaningCount(versionId, "DRAFT")).isEqualTo(SEGMENTS_PER_TOPIC);
    }

    @Test
    void answersNotFoundForUnknownVersion() throws Exception {
        postAsAdmin(meaningsPath(2_000_000_000) + "/bulk-approve", "{\"filter\": {}}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(NOT_FOUND));
    }
}
