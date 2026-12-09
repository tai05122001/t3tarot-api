package vn.t3tarot.api.content.kbadmin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.content.kbadmin.KbAdminIntegrationTest;

class KbMeaningTransitionControllerTest extends KbAdminIntegrationTest {

    private static final String INVALID_TRANSITION = "error.card_meaning.invalid_transition";
    private static final String NOT_EDITABLE = "error.content_version.not_editable";
    private static final String NOTE_REQUIRED = "error.card_meaning.review_note_required";

    private int versionId;

    @BeforeEach
    void provideDraftVersion() {
        versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "DRAFT");
    }

    private String approvePath(long meaningId) {
        return meaningsPath(versionId) + "/" + meaningId + "/approve";
    }

    private String publishPath(long meaningId) {
        return meaningsPath(versionId) + "/" + meaningId + "/publish";
    }

    @Test
    void approvesToReviewedWithReviewerFromTokenAndWritesAudit() throws Exception {
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        postAsAdmin(approvePath(meaningId), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(meaningId))
                .andExpect(jsonPath("$.status").value("REVIEWED"))
                .andExpect(jsonPath("$.reviewedBy").value(ADMIN_ID.toString()))
                .andExpect(jsonPath("$.reviewedAt").isNotEmpty())
                .andExpect(jsonPath("$.publishedAt").doesNotExist());

        assertThat(meaningStatus(meaningId)).isEqualTo("REVIEWED");
        assertThat(auditCount("KB_MEANING_REVIEWED")).isEqualTo(1);
        Map<String, Object> audit = jdbcClient.sql("""
                        SELECT actor_type, entity_type, entity_id, details ->> 'toStatus' AS to_status,
                               details ->> 'fromStatus' AS from_status, details ->> 'bulk' AS bulk,
                               request_id
                        FROM audit_log WHERE action = 'KB_MEANING_REVIEWED' AND actor_id = :actorId
                        """)
                .param("actorId", ADMIN_ID.toString())
                .query()
                .singleRow();
        assertThat(audit)
                .containsEntry("actor_type", "STAFF")
                .containsEntry("entity_type", "CARD_MEANING")
                .containsEntry("entity_id", String.valueOf(meaningId))
                .containsEntry("from_status", "DRAFT")
                .containsEntry("to_status", "REVIEWED")
                .containsEntry("bulk", "false");
    }

    @Test
    void approvesStraightToPublishedWhenPublishIsTrue() throws Exception {
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "REVERSED");

        postAsAdmin(approvePath(meaningId), "{\"publish\": true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.reviewedBy").value(ADMIN_ID.toString()))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty());

        Integer publishedAtCount = scalar(
                Integer.class, "SELECT count(*) FROM card_meaning WHERE id = ? AND published_at IS NOT NULL", meaningId);
        assertThat(publishedAtCount).isEqualTo(1);
    }

    @Test
    void storesTrimmedReviewNote() throws Exception {
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        postAsAdmin(approvePath(meaningId), "{\"reviewNote\": \"  read and fine  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewNote").value("read and fine"));
    }

    @Test
    void answersConflictWhenTheMeaningWasAlreadyApproved() throws Exception {
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");
        postAsAdmin(approvePath(meaningId), null).andExpect(status().isOk());

        postAsAdmin(approvePath(meaningId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INVALID_TRANSITION));

        assertThat(auditCount("KB_MEANING_REVIEWED")).isEqualTo(1);
    }

    @Test
    void requiresReviewNoteForSensitiveCardAndApprovesWhenGiven() throws Exception {
        long meaningId = meaningId(versionId, SENSITIVE_CARD_ID, "UPRIGHT");

        postAsAdmin(approvePath(meaningId), "{\"reviewNote\": \"   \"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value(NOTE_REQUIRED));
        assertThat(meaningStatus(meaningId)).isEqualTo("DRAFT");

        postAsAdmin(approvePath(meaningId), "{\"reviewNote\": \"read as symbol of change\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVIEWED"))
                .andExpect(jsonPath("$.reviewNote").value("read as symbol of change"));
    }

    @Test
    void rejectsReviewNoteLongerThanLimit() throws Exception {
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        postAsAdmin(approvePath(meaningId), "{\"reviewNote\": \"" + "x".repeat(1001) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.invalid_param.is_invalid"))
                .andExpect(jsonPath("$.errors[0].field").value("reviewNote"))
                .andExpect(jsonPath("$.errors[0].code").value("error.invalid_param.length_out_of_range"));
    }

    @Test
    void rejectsMissingAndInvalidIdempotencyKey() throws Exception {
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        mockMvc.perform(postRequest(approvePath(meaningId), null).header(HttpHeaders.AUTHORIZATION, adminBearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.idempotency_key.is_missing"));
        mockMvc.perform(postRequest(approvePath(meaningId), null)
                        .header(HttpHeaders.AUTHORIZATION, adminBearer())
                        .header(IdempotencyKey.HEADER_NAME, "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.idempotency_key.is_invalid"));
        assertThat(meaningStatus(meaningId)).isEqualTo("DRAFT");
    }

    @Test
    void answersNotFoundForUnknownMeaning() throws Exception {
        postAsAdmin(approvePath(9_000_000_000_000L), null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.resource.not_found"));
    }

    @Test
    void doesNotApproveMeaningThroughAnotherVersionPath() throws Exception {
        int otherVersionId = createVersion("DRAFT");
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        postAsAdmin(meaningsPath(otherVersionId) + "/" + meaningId + "/approve", null)
                .andExpect(status().isNotFound());

        assertThat(meaningStatus(meaningId)).isEqualTo("DRAFT");
    }

    @Test
    void publishesReviewedMeaningAndKeepsTheReviewer() throws Exception {
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");
        UUID otherAdmin = UUID.randomUUID();
        postAsAdmin(approvePath(meaningId), null).andExpect(status().isOk());

        mockMvc.perform(postRequest(publishPath(meaningId), null)
                        .header(HttpHeaders.AUTHORIZATION, bearerWithRoles(otherAdmin, "ADMIN"))
                        .header(IdempotencyKey.HEADER_NAME, UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.reviewedBy").value(ADMIN_ID.toString()))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty());

        Integer publishAudits = scalar(
                Integer.class,
                "SELECT count(*) FROM audit_log WHERE action = 'KB_MEANING_PUBLISHED' AND actor_id = ?",
                otherAdmin.toString());
        assertThat(publishAudits).isEqualTo(1);
    }

    @Test
    void refusesToPublishADraftMeaning() throws Exception {
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        postAsAdmin(publishPath(meaningId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INVALID_TRANSITION));

        assertThat(meaningStatus(meaningId)).isEqualTo("DRAFT");
    }

    @Test
    void publishesSensitiveReviewedMeaningWithoutNewNote() throws Exception {
        long meaningId = meaningId(versionId, SENSITIVE_CARD_ID, "REVERSED");
        postAsAdmin(approvePath(meaningId), "{\"reviewNote\": \"checked\"}").andExpect(status().isOk());

        postAsAdmin(publishPath(meaningId), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewNote").value("checked"));
    }

    @Test
    void freezesMeaningsOfAnActiveVersion() throws Exception {
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");
        jdbcClient.sql("UPDATE content_version SET status = 'ACTIVE', activated_at = now() WHERE id = :id")
                .param("id", versionId)
                .update();

        postAsAdmin(approvePath(meaningId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(NOT_EDITABLE));
        postAsAdmin(publishPath(meaningId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(NOT_EDITABLE));

        assertThat(meaningStatus(meaningId)).isEqualTo("DRAFT");
        assertThat(auditCount("KB_MEANING_REVIEWED")).isZero();
    }

    @Test
    void freezesMeaningsOfARetiredVersion() throws Exception {
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");
        jdbcClient.sql("UPDATE content_version SET status = 'RETIRED', activated_at = now() WHERE id = :id")
                .param("id", versionId)
                .update();

        postAsAdmin(approvePath(meaningId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(NOT_EDITABLE));
    }
}
