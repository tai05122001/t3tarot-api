package vn.t3tarot.api.content.shared.enumeration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ErrorCodeFormat;

class ContentErrorCodeTest {

    @Test
    void everyCodeMatchesTheCodeFormat() {
        assertThat(Arrays.stream(ContentErrorCode.values()).map(ContentErrorCode::code))
                .allMatch(ErrorCodeFormat::isValid);
    }

    @Test
    void codesAreUnique() {
        assertThat(Arrays.stream(ContentErrorCode.values()).map(ContentErrorCode::code))
                .doesNotHaveDuplicates();
    }

    @Test
    void codesDoNotCollideWithCommonCodes() {
        assertThat(Arrays.stream(ContentErrorCode.values()).map(ContentErrorCode::code))
                .doesNotContainAnyElementsOf(
                        Arrays.stream(CommonErrorCode.values()).map(CommonErrorCode::code).toList());
    }

    @ParameterizedTest
    @CsvSource({
        "CONTENT_VERSION_NOT_EDITABLE, error.content_version.not_editable, 409",
        "CONTENT_VERSION_INCOMPLETE, error.content_version.incomplete, 409",
        "CONTENT_VERSION_ACTIVATION_CONFLICT, error.content_version.activation_conflict, 409",
        "CONTENT_VERSION_INVALID_TRANSITION, error.content_version.invalid_transition, 409",
        "CARD_MEANING_INVALID_TRANSITION, error.card_meaning.invalid_transition, 409",
        "CARD_MEANING_REVIEW_NOTE_REQUIRED, error.card_meaning.review_note_required, 422",
        "CARD_MEANING_REQUIRES_INDIVIDUAL_REVIEW, error.card_meaning.requires_individual_review, 422"
    })
    void mapsEachCodeToItsPublishedValueAndStatus(ContentErrorCode errorCode, String code, int status) {
        assertThat(errorCode.code()).isEqualTo(code);
        assertThat(errorCode.httpStatus().value()).isEqualTo(status);
    }
}
