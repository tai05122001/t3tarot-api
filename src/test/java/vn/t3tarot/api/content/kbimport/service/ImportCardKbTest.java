package vn.t3tarot.api.content.kbimport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;
import vn.t3tarot.api.ApiIntegrationTest;
import vn.t3tarot.api.content.kbimport.config.KbImportProperties;
import vn.t3tarot.api.content.kbimport.dto.response.KbImportReport;

class ImportCardKbTest extends ApiIntegrationTest {

    private static final int TOTAL_SEGMENTS = 156;

    @Autowired
    private KbImportFacade facade;

    @Autowired
    private JsonMapper jsonMapper;

    @TempDir
    private Path tempDir;

    private String label;
    private KbDraftFixture fixture;

    @BeforeEach
    void prepare() throws IOException {
        label = "kb-" + UUID.randomUUID().toString().substring(0, 8);
        Map<Integer, String> codes = new LinkedHashMap<>();
        jdbcClient.sql("SELECT id, code FROM card ORDER BY id")
                .query((rs, rowNum) -> Map.entry(rs.getInt("id"), rs.getString("code")))
                .list()
                .forEach(entry -> codes.put(entry.getKey(), entry.getValue()));
        fixture = new KbDraftFixture(jsonMapper, codes, tempDir);
        fixture.write();
    }

    @AfterEach
    void cleanUp() {
        jdbcClient.sql("""
                        DELETE FROM card_meaning
                        WHERE content_version_id IN (SELECT id FROM content_version WHERE label = :label)
                        """)
                .param("label", label)
                .update();
        jdbcClient.sql("DELETE FROM content_version WHERE label = :label").param("label", label).update();
    }

    private KbImportProperties options(boolean dryRun) {
        return new KbImportProperties(true, tempDir.toString(), dryRun, label, false);
    }

    private int versionCount() {
        return scalar(Integer.class, "SELECT count(*) FROM content_version WHERE label = ?", label);
    }

    private int meaningCount() {
        return scalar(Integer.class, """
                SELECT count(*) FROM card_meaning m JOIN content_version v ON v.id = m.content_version_id
                WHERE v.label = ?
                """, label);
    }

    @Test
    void writesNothingWhenDryRun() {
        KbImportReport report = facade.importCardKb(options(true));

        assertThat(report).isEqualTo(new KbImportReport(true, label, TOTAL_SEGMENTS, TOTAL_SEGMENTS, 0));
        assertThat(versionCount()).isZero();
        assertThat(meaningCount()).isZero();
    }

    @Test
    void importsEverySegmentAsDraftIntoAnInactiveVersion() {
        KbImportReport report = facade.importCardKb(options(false));

        assertThat(report).isEqualTo(new KbImportReport(false, label, TOTAL_SEGMENTS, TOTAL_SEGMENTS, 0));
        assertThat(scalar(String.class, "SELECT status FROM content_version WHERE label = ?", label))
                .isEqualTo("DRAFT");
        assertThat(scalar(Boolean.class, "SELECT activated_at IS NULL FROM content_version WHERE label = ?", label))
                .isTrue();
        assertThat(meaningCount()).isEqualTo(TOTAL_SEGMENTS);
        assertThat(scalar(Integer.class, """
                SELECT count(*) FROM card_meaning m JOIN content_version v ON v.id = m.content_version_id
                WHERE v.label = ? AND m.status = 'DRAFT' AND m.topic = 'GENERAL' AND m.drafted_by = 'ai-draft'
                  AND m.reviewed_by IS NULL AND m.reviewed_at IS NULL AND m.published_at IS NULL
                  AND m.review_note IS NULL
                """, label)).isEqualTo(TOTAL_SEGMENTS);
        assertThat(scalar(Integer.class, """
                SELECT count(DISTINCT (m.card_id, m.orientation)) FROM card_meaning m
                JOIN content_version v ON v.id = m.content_version_id WHERE v.label = ?
                """, label)).isEqualTo(TOTAL_SEGMENTS);
    }

    @Test
    void mapsKeywordsBodyAndSensesAndDropsReviewerNotes() {
        facade.importCardKb(options(false));

        Map<String, Object> upright = jdbcClient.sql("""
                        SELECT m.keywords::text AS keywords, m.body, m.senses::text AS senses
                        FROM card_meaning m JOIN content_version v ON v.id = m.content_version_id
                        WHERE v.label = :label AND m.card_id = 0 AND m.orientation = 'UPRIGHT'
                        """)
                .param("label", label)
                .query()
                .singleRow();

        assertThat(upright.get("keywords")).isEqualTo("{alpha,beta,gamma}");
        assertThat(upright.get("body")).isEqualTo(KbDraftFixture.SAMPLE_FIRST_BODY);
        assertThat(upright.get("senses").toString())
                .isEqualTo("[{\"type\": \"CORE\", \"meaning\": \"Nghia cot loi mau.\"}, "
                        + "{\"type\": \"CLASSICAL_WAITE\", \"meaning\": \"Nghia co dien mau.\"}]");
        String note = "%" + KbDraftFixture.REVIEWER_NOTE + "%";
        assertThat(scalar(Integer.class, """
                SELECT count(*) FROM card_meaning m JOIN content_version v ON v.id = m.content_version_id
                WHERE v.label = ? AND (m.body LIKE ? OR m.senses::text LIKE ? OR m.keywords::text LIKE ?)
                """, label, note, note, note)).isZero();
    }

    @Test
    void neverOverwritesAnExistingSegmentOnRerun() {
        facade.importCardKb(options(false));
        jdbcClient.sql("""
                        UPDATE card_meaning SET body = 'reviewer edit'
                        WHERE card_id = 0 AND orientation = 'UPRIGHT'
                          AND content_version_id = (SELECT id FROM content_version WHERE label = :label)
                        """)
                .param("label", label)
                .update();

        KbImportReport rerun = facade.importCardKb(options(false));

        assertThat(rerun).isEqualTo(new KbImportReport(false, label, TOTAL_SEGMENTS, 0, TOTAL_SEGMENTS));
        assertThat(meaningCount()).isEqualTo(TOTAL_SEGMENTS);
        assertThat(scalar(String.class, """
                SELECT m.body FROM card_meaning m JOIN content_version v ON v.id = m.content_version_id
                WHERE v.label = ? AND m.card_id = 0 AND m.orientation = 'UPRIGHT'
                """, label)).isEqualTo("reviewer edit");
        assertThat(versionCount()).isEqualTo(1);
    }

    @Test
    void dryRunOnAnImportedVersionCountsEverythingAsSkipped() {
        facade.importCardKb(options(false));

        KbImportReport report = facade.importCardKb(options(true));

        assertThat(report).isEqualTo(new KbImportReport(true, label, TOTAL_SEGMENTS, 0, TOTAL_SEGMENTS));
    }

    @Test
    void rerunFillsOnlyTheMissingSegment() {
        facade.importCardKb(options(false));
        jdbcClient.sql("""
                        DELETE FROM card_meaning
                        WHERE card_id = 77 AND orientation = 'REVERSED'
                          AND content_version_id = (SELECT id FROM content_version WHERE label = :label)
                        """)
                .param("label", label)
                .update();

        KbImportReport rerun = facade.importCardKb(options(false));

        assertThat(rerun).isEqualTo(new KbImportReport(false, label, TOTAL_SEGMENTS, 1, TOTAL_SEGMENTS - 1));
        assertThat(meaningCount()).isEqualTo(TOTAL_SEGMENTS);
    }

    @Test
    void writesNothingWhenAnyDraftIsInvalid() throws IOException {
        fixture.minorCard(3).put("code", "WRONG_CODE");
        fixture.write();

        assertThatThrownBy(() -> facade.importCardKb(options(false)))
                .isInstanceOfSatisfying(KbImportException.class, ex -> assertThat(ex.violations())
                        .containsExactly("card 25: code does not match the card table"));

        assertThat(versionCount()).isZero();
        assertThat(meaningCount()).isZero();
    }

    @Test
    void rejectsADirectoryWithTooFewCards() throws IOException {
        Path sampleOnly = Files.createDirectory(tempDir.resolve("sample-only"));
        try (InputStream sample = new ClassPathResource(KbDraftFixture.SAMPLE_RESOURCE).getInputStream()) {
            Files.copy(sample, sampleOnly.resolve("general-sample.json"));
        }
        KbImportProperties options = new KbImportProperties(true, sampleOnly.toString(), false, label, false);

        assertThatThrownBy(() -> facade.importCardKb(options))
                .isInstanceOfSatisfying(KbImportException.class, ex -> assertThat(ex.violations()).hasSize(77));

        assertThat(versionCount()).isZero();
    }

    @Test
    void refusesAContentVersionThatIsNotDraftEvenInDryRun() {
        jdbcClient.sql("INSERT INTO content_version (label, status) VALUES (:label, 'RETIRED')")
                .param("label", label)
                .update();

        assertThatThrownBy(() -> facade.importCardKb(options(false)))
                .isInstanceOf(KbImportException.class)
                .hasMessageContaining("RETIRED");
        assertThatThrownBy(() -> facade.importCardKb(options(true)))
                .isInstanceOf(KbImportException.class)
                .hasMessageContaining("RETIRED");

        assertThat(meaningCount()).isZero();
    }

    @Test
    void failsClearlyWhenTheDirectoryIsMissing() {
        KbImportProperties missing =
                new KbImportProperties(true, tempDir.resolve("absent").toString(), false, label, false);

        assertThatThrownBy(() -> facade.importCardKb(missing))
                .isInstanceOf(KbImportException.class)
                .hasMessageContaining("does not exist");
        assertThat(List.of(versionCount(), meaningCount())).containsOnly(0);
    }
}
