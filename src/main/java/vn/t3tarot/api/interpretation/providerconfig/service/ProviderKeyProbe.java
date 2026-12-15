package vn.t3tarot.api.interpretation.providerconfig.service;

import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
class ProviderKeyProbe {

    private final Environment environment;

    boolean isPresent(String apiKeyEnv) {
        return StringUtils.hasText(environment.getProperty(apiKeyEnv));
    }
}
