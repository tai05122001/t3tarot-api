package vn.t3tarot.api.interpretation.providerconfig.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.audit.AuditActorType;
import vn.t3tarot.api.audit.AuditApi;
import vn.t3tarot.api.audit.AuditEntry;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.interpretation.providerconfig.config.LlmProviderLimitsProperties;
import vn.t3tarot.api.interpretation.providerconfig.dto.request.UpdateLlmProviderRequest;
import vn.t3tarot.api.interpretation.providerconfig.dto.response.LlmProviderResponse;
import vn.t3tarot.api.interpretation.providerconfig.entity.LlmProviderChange;
import vn.t3tarot.api.interpretation.providerconfig.entity.LlmProviderConfig;
import vn.t3tarot.api.interpretation.providerconfig.policy.ProviderConfigPolicy;
import vn.t3tarot.api.interpretation.providerconfig.repository.LlmProviderConfigHotPathRepository;
import vn.t3tarot.api.interpretation.shared.enumeration.InterpretationErrorCode;

@Component
@RequiredArgsConstructor
@Transactional
class UpdateLlmProvider {

    private static final String CHANGE_FORMAT = "%s->%s";

    private final VietnamClock clock;
    private final LlmProviderLimitsProperties limits;
    private final LlmProviderConfigHotPathRepository providers;
    private final ProviderKeyProbe keyProbe;
    private final AuditApi auditApi;

    LlmProviderResponse execute(UUID adminId, String code, IdempotencyKey key, UpdateLlmProviderRequest request) {
        LlmProviderChange change = toChange(request);
        LlmProviderConfig current = providers.find(code).orElseThrow(UpdateLlmProvider::notFound);
        Optional<LlmProviderConfig> replay = replayOf(current, key, change);
        if (replay.isPresent()) {
            return respond(replay.get());
        }
        if (current.revision() != change.expectedRevision()) {
            throw revisionConflict();
        }
        requireAllowed(change);
        Optional<LlmProviderConfig> updated =
                providers.updateIfRevisionMatches(code, change, key.value(), adminId, clock.instant());
        if (updated.isEmpty()) {
            return respond(lostRace(code, key, change));
        }
        recordAudit(adminId, current, updated.get());
        return respond(updated.get());
    }

    private LlmProviderConfig lostRace(String code, IdempotencyKey key, LlmProviderChange change) {
        LlmProviderConfig latest = providers.find(code).orElseThrow(UpdateLlmProvider::notFound);
        return replayOf(latest, key, change).orElseThrow(UpdateLlmProvider::revisionConflict);
    }

    private static Optional<LlmProviderConfig> replayOf(
            LlmProviderConfig current, IdempotencyKey key, LlmProviderChange change) {
        if (!key.value().equals(current.lastIdempotencyKey())) {
            return Optional.empty();
        }
        if (!current.isResultOf(change)) {
            throw new ApiException(CommonErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        return Optional.of(current);
    }

    private void requireAllowed(LlmProviderChange change) {
        if (!limits.isTimeoutAllowed(change.timeoutMs())) {
            throw new ApiException(InterpretationErrorCode.LLM_PROVIDER_TIMEOUT_OUT_OF_RANGE);
        }
        if (!limits.isMaxOutputTokensAllowed(change.maxOutputTokens())) {
            throw new ApiException(InterpretationErrorCode.LLM_PROVIDER_MAX_OUTPUT_OUT_OF_RANGE);
        }
        if (change.enabled() && !keyProbe.isPresent(change.apiKeyEnv())) {
            throw new ApiException(InterpretationErrorCode.LLM_PROVIDER_KEY_NOT_PRESENT);
        }
    }

    private void recordAudit(UUID adminId, LlmProviderConfig before, LlmProviderConfig after) {
        Map<String, String> details = new LinkedHashMap<>();
        putIfChanged(details, "enabled", before.enabled(), after.enabled());
        putIfChanged(details, "model", before.model(), after.model());
        putIfChanged(details, "timeoutMs", before.timeoutMs(), after.timeoutMs());
        putIfChanged(details, "maxOutputTokens", before.maxOutputTokens(), after.maxOutputTokens());
        putIfChanged(details, "priority", before.priority(), after.priority());
        putIfChanged(details, "apiKeyEnv", before.apiKeyEnv(), after.apiKeyEnv());
        details.put(ProviderConfigPolicy.AUDIT_DETAIL_REVISION, String.valueOf(after.revision()));
        auditApi.record(new AuditEntry(
                AuditActorType.STAFF,
                adminId.toString(),
                ProviderConfigPolicy.AUDIT_ACTION_UPDATED,
                ProviderConfigPolicy.AUDIT_ENTITY_TYPE,
                after.code(),
                details));
    }

    private static void putIfChanged(Map<String, String> details, String field, Object before, Object after) {
        if (!before.equals(after)) {
            details.put(field, CHANGE_FORMAT.formatted(before, after));
        }
    }

    private LlmProviderResponse respond(LlmProviderConfig config) {
        return LlmProviderResponse.from(config, keyProbe.isPresent(config.apiKeyEnv()));
    }

    private static LlmProviderChange toChange(UpdateLlmProviderRequest request) {
        return new LlmProviderChange(
                request.enabled(),
                request.model(),
                request.timeoutMs(),
                request.maxOutputTokens(),
                request.priority(),
                request.apiKeyEnv(),
                request.revision());
    }

    private static ApiException notFound() {
        return new ApiException(InterpretationErrorCode.LLM_PROVIDER_NOT_FOUND);
    }

    private static ApiException revisionConflict() {
        return new ApiException(InterpretationErrorCode.LLM_PROVIDER_REVISION_CONFLICT);
    }
}
