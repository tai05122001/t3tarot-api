package vn.t3tarot.api.interpretation.shared.enumeration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import vn.t3tarot.api.common.error.ErrorCodeFormat;

class InterpretationErrorCodeTest {

    @Test
    void everyCodeMatchesTheCodeFormat() {
        assertThat(Arrays.stream(InterpretationErrorCode.values()).map(InterpretationErrorCode::code))
                .allMatch(ErrorCodeFormat::isValid);
    }

    @Test
    void codesAreUnique() {
        assertThat(Arrays.stream(InterpretationErrorCode.values()).map(InterpretationErrorCode::code))
                .doesNotHaveDuplicates();
    }

    @ParameterizedTest
    @CsvSource({
        "LLM_PROVIDER_NOT_FOUND, error.llm_provider.not_found, 404",
        "LLM_PROVIDER_REVISION_CONFLICT, error.llm_provider.revision_conflict, 409",
        "LLM_PROVIDER_KEY_NOT_PRESENT, error.llm_provider.key_not_present, 422",
        "LLM_PROVIDER_TIMEOUT_OUT_OF_RANGE, error.llm_provider.timeout_out_of_range, 422",
        "LLM_PROVIDER_MAX_OUTPUT_OUT_OF_RANGE, error.llm_provider.max_output_out_of_range, 422"
    })
    void mapsEachCodeToItsPublishedValueAndStatus(InterpretationErrorCode errorCode, String code, int status) {
        assertThat(errorCode.code()).isEqualTo(code);
        assertThat(errorCode.httpStatus().value()).isEqualTo(status);
    }
}
