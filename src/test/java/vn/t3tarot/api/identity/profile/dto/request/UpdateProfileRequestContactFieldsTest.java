package vn.t3tarot.api.identity.profile.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

class UpdateProfileRequestContactFieldsTest {

    @Test
    void countsEachNewFieldAsAChangeEvenWhenItIsAnEmptyString() {
        assertThat(new UpdateProfileRequest(null, null, "0900000000", null, null).hasChanges()).isTrue();
        assertThat(new UpdateProfileRequest(null, null, null, "AVATAR_01", null).hasChanges()).isTrue();
        assertThat(new UpdateProfileRequest(null, null, null, null, "1995-08-15").hasChanges()).isTrue();
        assertThat(new UpdateProfileRequest(null, null, "", null, null).hasChanges()).isTrue();
        assertThat(new UpdateProfileRequest(null, null, null, "", null).hasChanges()).isTrue();
        assertThat(new UpdateProfileRequest(null, null, null, null, "").hasChanges()).isTrue();
    }

    @Test
    void reportsNoChangeWhenEveryFieldIsAbsent() {
        assertThat(new UpdateProfileRequest(null, null, null, null, null).hasChanges()).isFalse();
    }

    @Test
    void keepsTheNewFieldsExactlyAsSent() {
        UpdateProfileRequest request = new UpdateProfileRequest(null, null, " 0900 000 000 ", " AVATAR_01", "1995-08-15 ");

        assertThat(request.phone()).isEqualTo(" 0900 000 000 ");
        assertThat(request.avatarCode()).isEqualTo(" AVATAR_01");
        assertThat(request.birthDate()).isEqualTo("1995-08-15 ");
    }

    @Test
    void doesNotPrintPersonalData() {
        String printed = new UpdateProfileRequest("secret name", ReversalMode.OFF, "0911111111", "AVATAR_01", "1995-08-15")
                .toString();

        assertThat(printed)
                .contains("OFF")
                .doesNotContain("0911111111")
                .doesNotContain("1995-08-15")
                .doesNotContain("secret name")
                .doesNotContain("AVATAR_01");
    }
}
