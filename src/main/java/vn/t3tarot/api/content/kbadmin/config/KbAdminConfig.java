package vn.t3tarot.api.content.kbadmin.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(KbAdminProperties.class)
class KbAdminConfig {
}
