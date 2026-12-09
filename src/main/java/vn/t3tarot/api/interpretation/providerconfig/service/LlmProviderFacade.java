package vn.t3tarot.api.interpretation.providerconfig.service;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.interpretation.providerconfig.dto.request.UpdateLlmProviderRequest;
import vn.t3tarot.api.interpretation.providerconfig.dto.response.LlmProviderResponse;

@Slf4j
@Service
@RequiredArgsConstructor
public class LlmProviderFacade {

    private final ListLlmProviders listLlmProviders;
    private final UpdateLlmProvider updateLlmProvider;

    public List<LlmProviderResponse> list() {
        return listLlmProviders.execute(false);
    }

    public List<LlmProviderResponse> listEnabledByPriority() {
        return listLlmProviders.execute(true);
    }

    public LlmProviderResponse update(
            UUID adminId, String code, IdempotencyKey idempotencyKey, UpdateLlmProviderRequest request) {
        LlmProviderResponse response = updateLlmProvider.execute(adminId, code, idempotencyKey, request);
        log.info("llmprovider.update adminId={} code={} enabled={}", adminId, response.code(), response.enabled());
        return response;
    }
}
