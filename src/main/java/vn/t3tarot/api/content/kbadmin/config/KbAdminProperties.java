package vn.t3tarot.api.content.kbadmin.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;
import vn.t3tarot.api.content.MeaningTopic;

@Validated
@ConfigurationProperties("t3tarot.kb-admin")
public record KbAdminProperties(
        @NotEmpty @DefaultValue("GENERAL") Set<MeaningTopic> requiredTopics,
        @Min(1) @Max(936) @DefaultValue("50") int bulkMaxSize,
        @DefaultValue({"13", "15", "16"}) Set<@Min(0) @Max(77) Integer> sensitiveCardIds) {

    public KbAdminProperties {
        requiredTopics = Set.copyOf(requiredTopics);
        sensitiveCardIds = Set.copyOf(sensitiveCardIds);
    }

    public boolean isSensitive(int cardId) {
        return sensitiveCardIds.contains(cardId);
    }
}
