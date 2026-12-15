package vn.t3tarot.api.common.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("t3tarot.security.access-token-revocation")
public record AccessTokenRevocationProperties(@DefaultValue("true") boolean enabled) {}
