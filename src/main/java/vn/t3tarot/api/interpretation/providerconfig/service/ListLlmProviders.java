package vn.t3tarot.api.interpretation.providerconfig.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.interpretation.providerconfig.dto.response.LlmProviderResponse;
import vn.t3tarot.api.interpretation.providerconfig.repository.LlmProviderConfigHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ListLlmProviders {

    private final LlmProviderConfigHotPathRepository providers;
    private final ProviderKeyProbe keyProbe;

    List<LlmProviderResponse> execute(boolean enabledOnly) {
        return (enabledOnly ? providers.findEnabled() : providers.findAll())
                .stream()
                .map(config -> LlmProviderResponse.from(config, keyProbe.isPresent(config.apiKeyEnv())))
                .toList();
    }
}
