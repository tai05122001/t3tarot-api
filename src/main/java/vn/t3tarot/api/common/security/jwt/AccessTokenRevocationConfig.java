package vn.t3tarot.api.common.security.jwt;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AccessTokenRevocationProperties.class)
class AccessTokenRevocationConfig {}
