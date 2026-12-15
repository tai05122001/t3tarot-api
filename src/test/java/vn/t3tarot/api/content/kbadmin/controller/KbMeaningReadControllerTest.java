package vn.t3tarot.api.content.kbadmin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import vn.t3tarot.api.content.kbadmin.KbAdminIntegrationTest;

class KbMeaningReadControllerTest extends KbAdminIntegrationTest {

    private static final String NOT_FOUND = "error.resource.not_found";
    private static final String INVALID_PARAM = "error.invalid_param.is_invalid";

    @Test
    void listsVersionsWithCountsByStatus() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "DRAFT");

        String body = bodyOf(getAsAdmin(VERSIONS_PATH).andExpect(status().isOk()));

        List<Integer> draftCounts = JsonPath.read(body, "$[?(@.id == " + versionId + ")].draftCount");
        List<String> statuses = JsonPath.read(body, "$[?(@.id == " + versionId + ")].status");
        assertThat(draftCounts).containsExactly(SEGMENTS_PER_TOPIC);
        assertThat(statuses).containsExactly("DRAFT");
    }

    @Test
    void reportsCoverageWithMissingSegmentsWhenNothingIsPublished() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "DRAFT");

        getAsAdmin(VERSIONS_PATH + "/" + versionId + "/coverage")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionId").value(versionId))
                .andExpect(jsonPath("$.requiredTopics[0]").value("GENERAL"))
                .andExpect(jsonPath("$.requiredSegmentCount").value(SEGMENTS_PER_TOPIC))
                .andExpect(jsonPath("$.publishedSegmentCount").value(0))
                .andExpect(jsonPath("$.isComplete").value(false))
                .andExpect(jsonPath("$.draftCount").value(SEGMENTS_PER_TOPIC))
                .andExpect(jsonPath("$.missing.length()").value(SEGMENTS_PER_TOPIC))
                .andExpect(jsonPath("$.missing[0].status").value("DRAFT"));
    }

    @Test
    void reportsMissingSegmentWithNullStatusWhenAMeaningRowDoesNotExist() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");
        jdbcClient.sql("DELETE FROM card_meaning WHERE id = :id")
                .param("id", meaningId(versionId, PLAIN_CARD_ID, "REVERSED"))
                .update();

        getAsAdmin(VERSIONS_PATH + "/" + versionId + "/coverage")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isComplete").value(false))
                .andExpect(jsonPath("$.publishedSegmentCount").value(SEGMENTS_PER_TOPIC - 1))
                .andExpect(jsonPath("$.missing.length()").value(1))
                .andExpect(jsonPath("$.missing[0].cardId").value(PLAIN_CARD_ID))
                .andExpect(jsonPath("$.missing[0].orientation").value("REVERSED"))
                .andExpect(jsonPath("$.missing[0].status").doesNotExist());
    }

    @Test
    void reportsCompleteCoverageWhenEveryRequiredSegmentIsPublishedAndIgnoresOtherTopics() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "PUBLISHED");
        seedMeanings(versionId, "LOVE", "DRAFT");

        getAsAdmin(VERSIONS_PATH + "/" + versionId + "/coverage")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isComplete").value(true))
                .andExpect(jsonPath("$.publishedSegmentCount").value(SEGMENTS_PER_TOPIC))
                .andExpect(jsonPath("$.draftCount").value(SEGMENTS_PER_TOPIC))
                .andExpect(jsonPath("$.missing.length()").value(0));
    }

    @Test
    void answersNotFoundForCoverageOfUnknownVersion() throws Exception {
        getAsAdmin(VERSIONS_PATH + "/2000000000/coverage")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(NOT_FOUND));
    }

    @Test
    void filtersMeaningsByCardOrientationAndTopic() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "DRAFT");
        seedMeanings(versionId, "LOVE", "DRAFT");

        getAsAdmin(meaningsPath(versionId), "cardId", "22", "orientation", "REVERSED", "topic", "GENERAL")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].cardId").value(22))
                .andExpect(jsonPath("$.items[0].cardCode").value("ACE_OF_WANDS"))
                .andExpect(jsonPath("$.items[0].orientation").value("REVERSED"))
                .andExpect(jsonPath("$.items[0].topic").value("GENERAL"))
                .andExpect(jsonPath("$.items[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.items[0].draftedBy").value("ai-draft"))
                .andExpect(jsonPath("$.items[0].body").doesNotExist());
    }

    @Test
    void paginatesMeaningsByStatusInServerOrder() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "DRAFT");

        getAsAdmin(meaningsPath(versionId), "status", "DRAFT", "size", "50")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(50))
                .andExpect(jsonPath("$.totalItems").value(SEGMENTS_PER_TOPIC))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items[0].cardId").value(0))
                .andExpect(jsonPath("$.items[0].orientation").value("REVERSED"))
                .andExpect(jsonPath("$.items[1].orientation").value("UPRIGHT"));
        getAsAdmin(meaningsPath(versionId), "status", "PUBLISHED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"size=51", "size=0", "page=-1", "topic=FOO", "status=DONE", "orientation=SIDEWAYS", "cardId=78"})
    void rejectsInvalidListParameters(String parameter) throws Exception {
        int versionId = createVersion("DRAFT");
        String[] pair = parameter.split("=");

        getAsAdmin(meaningsPath(versionId), pair[0], pair[1])
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(INVALID_PARAM));
    }

    @Test
    void answersNotFoundForListOfUnknownVersion() throws Exception {
        getAsAdmin(meaningsPath(2_000_000_000))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(NOT_FOUND));
    }

    @Test
    void viewsOneMeaningWithKeywordsBodyAndSensesInOrder() throws Exception {
        int versionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "DRAFT");
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        getAsAdmin(meaningsPath(versionId) + "/" + meaningId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(meaningId))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.reviewedBy").doesNotExist())
                .andExpect(jsonPath("$.keywords[0]").value("keyword one"))
                .andExpect(jsonPath("$.body").value("body text of the meaning"))
                .andExpect(jsonPath("$.senses[0].type").value("CORE"))
                .andExpect(jsonPath("$.senses[1].type").value("OTHER"))
                .andExpect(jsonPath("$.senses[1].meaning").value("second sense text"));
    }

    @Test
    void answersNotFoundForUnknownMeaningAndForMeaningOfAnotherVersion() throws Exception {
        int versionId = createVersion("DRAFT");
        int otherVersionId = createVersion("DRAFT");
        seedMeanings(versionId, "GENERAL", "DRAFT");
        long meaningId = meaningId(versionId, PLAIN_CARD_ID, "UPRIGHT");

        getAsAdmin(meaningsPath(versionId) + "/9000000000000")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(NOT_FOUND));
        getAsAdmin(meaningsPath(otherVersionId) + "/" + meaningId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(NOT_FOUND));
    }
}
