package vn.t3tarot.api.identity.profile.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.constant.ViolationCodes;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.error.FieldViolation;
import vn.t3tarot.api.common.error.InvalidParamException;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.identity.profile.config.ProfileProperties;
import vn.t3tarot.api.identity.profile.dto.request.UpdateProfileRequest;
import vn.t3tarot.api.identity.profile.dto.response.ProfileResponse;
import vn.t3tarot.api.identity.profile.entity.FieldAssignment;
import vn.t3tarot.api.identity.profile.entity.Profile;
import vn.t3tarot.api.identity.profile.entity.ProfileChange;
import vn.t3tarot.api.identity.profile.policy.ProfilePolicy;
import vn.t3tarot.api.identity.profile.repository.ProfileHotPathRepository;
import vn.t3tarot.api.identity.shared.enumeration.IdentityErrorCode;
import vn.t3tarot.api.reading.ReadingApi;

@Component
@RequiredArgsConstructor
@Transactional
class UpdateProfile {

    private static final String PHONE_FIELD = "phone";
    private static final String AVATAR_CODE_FIELD = "avatarCode";
    private static final String BIRTH_DATE_FIELD = "birthDate";

    private final VietnamClock clock;
    private final ProfileProperties properties;
    private final ProfileHotPathRepository profiles;
    private final ReadingApi readingApi;

    ProfileResponse execute(UUID userId, UpdateProfileRequest request) {
        if (!request.hasChanges()) {
            throw new ApiException(CommonErrorCode.INVALID_PARAM);
        }
        List<FieldViolation> violations = new ArrayList<>();
        FieldAssignment<String> phone = assignPhone(request.phone(), violations);
        FieldAssignment<String> avatarCode = assignAvatarCode(request.avatarCode(), violations);
        FieldAssignment<LocalDate> birthDate = assignBirthDate(request.birthDate(), violations);
        if (!violations.isEmpty()) {
            throw new InvalidParamException(violations);
        }
        if (request.reversalMode() != null && !ProfilePolicy.isSelectable(request.reversalMode())) {
            throw new ApiException(IdentityErrorCode.PROFILE_REVERSAL_MODE_UNSUPPORTED);
        }
        ProfileChange change =
                new ProfileChange(request.displayName(), request.reversalMode(), phone, avatarCode, birthDate);
        Profile profile = profiles.update(userId, change, clock.instant())
                .orElseThrow(() -> new ApiException(CommonErrorCode.FORBIDDEN));
        return ProfileResponse.from(profile, readingApi.countReadings(userId));
    }

    private static FieldAssignment<String> assignPhone(String raw, List<FieldViolation> violations) {
        if (raw == null) {
            return FieldAssignment.unchanged();
        }
        if (raw.isEmpty()) {
            return FieldAssignment.clear();
        }
        return ProfilePolicy.normalizePhone(raw)
                .map(FieldAssignment::set)
                .orElseGet(() -> reject(PHONE_FIELD, ViolationCodes.INVALID_FORMAT, violations));
    }

    private FieldAssignment<String> assignAvatarCode(String raw, List<FieldViolation> violations) {
        if (raw == null) {
            return FieldAssignment.unchanged();
        }
        if (raw.isEmpty()) {
            return FieldAssignment.clear();
        }
        if (!properties.isAvatarAllowed(raw)) {
            return reject(AVATAR_CODE_FIELD, ViolationCodes.IS_INVALID, violations);
        }
        return FieldAssignment.set(raw);
    }

    private FieldAssignment<LocalDate> assignBirthDate(String raw, List<FieldViolation> violations) {
        if (raw == null) {
            return FieldAssignment.unchanged();
        }
        if (raw.isEmpty()) {
            return FieldAssignment.clear();
        }
        LocalDate parsed = ProfilePolicy.parseBirthDate(raw).orElse(null);
        if (parsed == null) {
            return reject(BIRTH_DATE_FIELD, ViolationCodes.INVALID_FORMAT, violations);
        }
        if (!ProfilePolicy.isBirthDateInRange(parsed, clock.today())) {
            return reject(BIRTH_DATE_FIELD, ViolationCodes.OUT_OF_RANGE, violations);
        }
        return FieldAssignment.set(parsed);
    }

    private static <T> FieldAssignment<T> reject(String field, String code, List<FieldViolation> violations) {
        violations.add(new FieldViolation(field, code));
        return FieldAssignment.unchanged();
    }
}
