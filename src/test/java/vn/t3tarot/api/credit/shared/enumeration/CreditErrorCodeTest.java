package vn.t3tarot.api.credit.shared.enumeration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import vn.t3tarot.api.common.error.ErrorCodeFormat;

class CreditErrorCodeTest {

    @Test
    void everyCodeMatchesTheCodeFormat() {
        assertThat(Arrays.stream(CreditErrorCode.values()).map(CreditErrorCode::code))
                .allMatch(ErrorCodeFormat::isValid);
    }

    @Test
    void codesAreUnique() {
        assertThat(Arrays.stream(CreditErrorCode.values()).map(CreditErrorCode::code))
                .doesNotHaveDuplicates();
    }

    @ParameterizedTest
    @CsvSource({
        "INSUFFICIENT_BALANCE, error.credit.insufficient_balance, 402",
        "QUESTION_LIMIT_OUT_OF_RANGE, error.credit.question_limit_out_of_range, 400"
    })
    void mapsEachCodeToItsPublishedValueAndStatus(CreditErrorCode errorCode, String code, int status) {
        assertThat(errorCode.code()).isEqualTo(code);
        assertThat(errorCode.httpStatus().value()).isEqualTo(status);
    }

    @Test
    void ledgerEntryTypesMatchTheDatabaseCheck() {
        assertThat(Arrays.stream(LedgerEntryType.values()).map(Enum::name))
                .containsExactly("GRANT", "DEBIT", "REFUND", "EXPIRE", "TOPUP", "ADJUST");
    }
}
