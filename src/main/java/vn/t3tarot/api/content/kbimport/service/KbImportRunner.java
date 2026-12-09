package vn.t3tarot.api.content.kbimport.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.content.kbimport.config.KbImportProperties;
import vn.t3tarot.api.content.kbimport.dto.response.KbImportReport;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "t3tarot.kb-import", name = "enabled", havingValue = "true")
class KbImportRunner implements ApplicationRunner {

    private final KbImportFacade facade;
    private final KbImportProperties properties;
    private final ConfigurableApplicationContext context;

    @Override
    public void run(ApplicationArguments args) {
        KbImportReport report = facade.importCardKb(properties);
        if (report.dryRun()) {
            log.info("kb-import dry-run: would add {} segment(s), skip {} existing, nothing written",
                    report.added(), report.skipped());
        } else {
            log.info("kb-import done: added {} segment(s), skipped {} existing", report.added(), report.skipped());
        }
        if (properties.exitAfterRun()) {
            SpringApplication.exit(context, () -> 0);
        }
    }
}
