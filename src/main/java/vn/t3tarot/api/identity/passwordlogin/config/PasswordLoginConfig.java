package vn.t3tarot.api.identity.passwordlogin.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PasswordLoginProperties.class)
class PasswordLoginConfig {
}
