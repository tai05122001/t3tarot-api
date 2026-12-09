package vn.t3tarot.api.reading.shared.enumeration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import vn.t3tarot.api.common.error.ErrorCodeFormat;

class ReadingErrorCodeTest {

    @Test
    void everyCodeMatchesTheCodeFormat() {
        assertThat(Arrays.stream(ReadingErrorCode.values()).map(ReadingErrorCode::code))
                .allMatch(ErrorCodeFormat::isValid);
    }

    @Test
    void codesAreUnique() {
        assertThat(Arrays.stream(ReadingErrorCode.values()).map(ReadingErrorCode::code))
                .doesNotHaveDuplicates();
    }

    @ParameterizedTest
    @CsvSource({
        "DAILY_CARD_CONTENT_UNAVAILABLE, error.daily_card.content_unavailable, 503",
        "DAILY_CARD_REVERSAL_MODE_UNSUPPORTED, error.daily_card.reversal_mode_unsupported, 422",
        "SPREAD_PICKED_INVALID, error.spread.picked_invalid, 400",
        "SPREAD_CONTENT_UNAVAILABLE, error.spread.content_unavailable, 503",
        "SPREAD_REVERSAL_MODE_UNSUPPORTED, error.spread.reversal_mode_unsupported, 422"
    })
    void mapsEachCodeToItsPublishedValueAndStatus(ReadingErrorCode errorCode, String code, int status) {
        assertThat(errorCode.code()).isEqualTo(code);
        assertThat(errorCode.httpStatus().value()).isEqualTo(status);
    }
}
