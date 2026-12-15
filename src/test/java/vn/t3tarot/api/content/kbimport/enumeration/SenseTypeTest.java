package vn.t3tarot.api.content.kbimport.enumeration;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SenseTypeTest {

    @Test
    void parsesOnlyTheExactNames() {
        for (SenseType type : SenseType.values()) {
            assertThat(SenseType.parse(type.name())).contains(type);
        }
        assertThat(SenseType.parse("core")).isEmpty();
        assertThat(SenseType.parse("UNKNOWN")).isEmpty();
        assertThat(SenseType.parse(null)).isEmpty();
    }

    @Test
    void holdsTheNineAgreedTypes() {
        assertThat(SenseType.values())
                .extracting(Enum::name)
                .containsExactly(
                        "CORE", "OPPOSITE", "BLOCKED", "INTERNAL", "EXCESS", "SHADOW", "DEEPER", "CLASSICAL_WAITE",
                        "OTHER");
    }
}
