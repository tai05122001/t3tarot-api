package vn.t3tarot.api.identity.profile.policy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import vn.t3tarot.api.identity.profile.enumeration.ReversalMode;

class ProfilePolicyTest {

    @Test
    void letsTheUserSelectOffAndBlockedOnly() {
        assertThat(ProfilePolicy.isSelectable(ReversalMode.OFF)).isTrue();
        assertThat(ProfilePolicy.isSelectable(ReversalMode.BLOCKED)).isTrue();
        assertThat(ProfilePolicy.isSelectable(ReversalMode.OPPOSITE)).isFalse();
    }
}
