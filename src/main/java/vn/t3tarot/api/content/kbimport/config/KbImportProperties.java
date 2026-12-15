package vn.t3tarot.api.content.kbimport.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("t3tarot.kb-import")
public record KbImportProperties(
        @DefaultValue("false") boolean enabled,
        @NotBlank @DefaultValue("docs/card-kb/drafts") String directory,
        @DefaultValue("false") boolean dryRun,
        @NotBlank @Size(max = 32) @DefaultValue("kb-draft") String contentVersionLabel,
        @DefaultValue("true") boolean exitAfterRun) {
}
