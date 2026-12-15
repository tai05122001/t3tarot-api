package vn.t3tarot.api.interpretation.providerconfig.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LlmProviderLimitsProperties.class)
class LlmProviderLimitsConfig {
}
