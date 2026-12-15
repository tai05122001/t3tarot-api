package vn.t3tarot.api.identity.profile.config;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import vn.t3tarot.api.identity.profile.policy.ProfilePolicy;

@Validated
@ConfigurationProperties("t3tarot.identity.profile")
public record ProfileProperties(@NotEmpty Set<@Pattern(regexp = ProfilePolicy.AVATAR_CODE_REGEX) String> avatarCodes) {

    public ProfileProperties {
        avatarCodes = avatarCodes == null
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(avatarCodes));
    }

    public boolean isAvatarAllowed(String avatarCode) {
        return avatarCodes.contains(avatarCode);
    }

    public List<String> orderedAvatarCodes() {
        return List.copyOf(avatarCodes);
    }
}
