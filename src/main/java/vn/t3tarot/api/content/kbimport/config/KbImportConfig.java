package vn.t3tarot.api.content.kbimport.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(KbImportProperties.class)
class KbImportConfig {
}
