package vn.t3tarot.api.content.kbadmin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.content.ActiveContentView;
import vn.t3tarot.api.content.ContentApi;
import vn.t3tarot.api.content.kbadmin.KbAdminIntegrationTest;

class KbVersionActivationControllerTest extends KbAdminIntegrationTest {

    private static final String INCOMPLETE = "error.content_version.incomplete";
    private static final String INVALID_TRANSITION = "error.content_version.invalid_transition";

    @Autowired
    private ContentApi contentApi;

    private String activatePath(int versionId) {
        return VERSIONS_PATH + "/" + versionId + "/activate";
    }

    @Test
    void activatesCompleteDraftVersionWhenNothingIsActive() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");

        postAsAdmin(activatePath(versionId), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionId").value(versionId))
                .andExpect(jsonPath("$.activatedAt").isNotEmpty())
                .andExpect(jsonPath("$.previousActiveVersionId").doesNotExist());

        assertThat(versionStatus(versionId)).isEqualTo("ACTIVE");
        Optional<ActiveContentView> active = contentApi.findActiveContent();
        assertThat(active).map(ActiveContentView::contentVersionId).contains(versionId);
        assertThat(contentApi.hasPublishedMeaning(
                        versionId, PLAIN_CARD_ID, vn.t3tarot.api.content.CardOrientation.UPRIGHT,
                        vn.t3tarot.api.content.MeaningTopic.GENERAL))
                .isTrue();
    }

    @Test
    void retiresThePreviousActiveVersionInTheSameStep() throws Exception {
        int previousId = createVersion("ACTIVE");
        seedMeanings(previousId, "GENERAL", "PUBLISHED");
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");

        postAsAdmin(activatePath(versionId), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previousActiveVersionId").value(previousId));

        assertThat(versionStatus(versionId)).isEqualTo("ACTIVE");
        assertThat(versionStatus(previousId)).isEqualTo("RETIRED");
        assertThat(scalar(Integer.class, "SELECT count(*) FROM content_version WHERE status = 'ACTIVE'")).isEqualTo(1);
        assertThat(meaningCount(previousId, "PUBLISHED")).isEqualTo(SEGMENTS_PER_TOPIC);
    }

    @Test
    void writesAuditWithoutAnyMeaningText() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");

        postAsAdmin(activatePath(versionId), null).andExpect(status().isOk());

        assertThat(auditCount("KB_VERSION_ACTIVATED")).isEqualTo(1);
        String details = scalar(
                String.class,
                "SELECT CAST(details AS text) FROM audit_log WHERE action = 'KB_VERSION_ACTIVATED' AND entity_id = ?",
                String.valueOf(versionId));
        assertThat(details).contains("\"previousActiveId\"", "\"requiredTopics\"", "\"segmentCount\"");
        assertThat(details).doesNotContain("body text of the meaning");
    }

    @Test
    void refusesWhenOneRequiredMeaningIsOnlyReviewed() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");
        jdbcClient.sql("UPDATE card_meaning SET status = 'REVIEWED', published_at = NULL WHERE id = :id")
                .param("id", meaningId(versionId, PLAIN_CARD_ID, "REVERSED"))
                .update();

        postAsAdmin(activatePath(versionId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INCOMPLETE));

        assertThat(versionStatus(versionId)).isEqualTo("DRAFT");
        assertThat(contentApi.findActiveContent()).isEmpty();
        assertThat(auditCount("KB_VERSION_ACTIVATED")).isZero();
    }

    @Test
    void refusesWhenOneRequiredMeaningRowIsMissing() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");
        jdbcClient.sql("DELETE FROM card_meaning WHERE id = :id")
                .param("id", meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT"))
                .update();

        postAsAdmin(activatePath(versionId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INCOMPLETE));
    }

    @Test
    void refusesEmptyVersion() throws Exception {
        int versionId = createVersion("DRAFT");

        postAsAdmin(activatePath(versionId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INCOMPLETE));
    }

    @Test
    void refusesWhenPublishedMeaningHasNoReviewerData() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");
        jdbcClient.sql("UPDATE card_meaning SET published_at = NULL WHERE id = :id")
                .param("id", meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT"))
                .update();

        postAsAdmin(activatePath(versionId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INCOMPLETE));
    }

    @Test
    void ignoresMeaningsOfTopicsThatAreNotRequired() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");
        seedMeanings(versionId, "LOVE", "DRAFT");

        postAsAdmin(activatePath(versionId), null).andExpect(status().isOk());

        assertThat(versionStatus(versionId)).isEqualTo("ACTIVE");
    }

    @Test
    void refusesToActivateAnActiveVersionAgain() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");
        postAsAdmin(activatePath(versionId), null).andExpect(status().isOk());

        postAsAdmin(activatePath(versionId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INVALID_TRANSITION));

        assertThat(versionStatus(versionId)).isEqualTo("ACTIVE");
    }

    @Test
    void refusesToActivateARetiredVersion() throws Exception {
        int versionId = createVersion("RETIRED");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");

        postAsAdmin(activatePath(versionId), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(INVALID_TRANSITION));

        assertThat(versionStatus(versionId)).isEqualTo("RETIRED");
    }

    @Test
    void answersNotFoundForUnknownVersion() throws Exception {
        postAsAdmin(activatePath(2_000_000_000), null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.resource.not_found"));
    }

    @Test
    void rejectsMissingAndInvalidIdempotencyKey() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");

        mockMvc.perform(postRequest(activatePath(versionId), null).header(HttpHeaders.AUTHORIZATION, adminBearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.idempotency_key.is_missing"));
        mockMvc.perform(postRequest(activatePath(versionId), null)
                        .header(HttpHeaders.AUTHORIZATION, adminBearer())
                        .header(IdempotencyKey.HEADER_NAME, "nope"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.idempotency_key.is_invalid"));

        assertThat(versionStatus(versionId)).isEqualTo("DRAFT");
    }
}
