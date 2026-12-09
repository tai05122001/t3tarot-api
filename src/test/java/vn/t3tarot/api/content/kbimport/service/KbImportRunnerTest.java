package vn.t3tarot.api.content.kbimport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import vn.t3tarot.api.content.kbimport.config.KbImportProperties;
import vn.t3tarot.api.content.kbimport.dto.response.KbImportReport;

class KbImportRunnerTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(KbImportProperties.class)
    static class PropertiesConfig {
    }

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfig.class, KbImportRunner.class)
            .withBean(KbImportFacade.class, () -> mock(KbImportFacade.class));

    private final KbImportFacade facade = mock(KbImportFacade.class);
    private final ConfigurableApplicationContext context = mock(ConfigurableApplicationContext.class);
    private final ApplicationArguments arguments = mock(ApplicationArguments.class);

    private KbImportProperties properties(boolean dryRun, boolean exitAfterRun) {
        return new KbImportProperties(true, "dir", dryRun, "label", exitAfterRun);
    }

    @Test
    void isNotRegisteredUnlessEnabledExplicitly() {
        contextRunner.run(started -> assertThat(started).doesNotHaveBean(KbImportRunner.class));
        contextRunner
                .withPropertyValues("t3tarot.kb-import.enabled=false")
                .run(started -> assertThat(started).doesNotHaveBean(KbImportRunner.class));
    }

    @Test
    void isRegisteredWhenEnabledAndBindsDefaults() {
        contextRunner
                .withPropertyValues("t3tarot.kb-import.enabled=true")
                .run(started -> {
                    assertThat(started).hasSingleBean(KbImportRunner.class);
                    KbImportProperties properties = started.getBean(KbImportProperties.class);
                    assertThat(properties.directory()).isEqualTo("docs/card-kb/drafts");
                    assertThat(properties.dryRun()).isFalse();
                    assertThat(properties.contentVersionLabel()).isEqualTo("kb-draft");
                    assertThat(properties.exitAfterRun()).isTrue();
                });
    }

    @Test
    void rejectsAContentVersionLabelLongerThanTheColumn() {
        contextRunner
                .withPropertyValues(
                        "t3tarot.kb-import.enabled=true", "t3tarot.kb-import.content-version-label=" + "x".repeat(33))
                .run(started -> assertThat(started).hasFailed());
    }

    @Test
    void closesTheContextAfterARealImportWhenExitAfterRunIsOn() {
        KbImportProperties properties = properties(false, true);
        when(facade.importCardKb(properties)).thenReturn(new KbImportReport(false, "label", 156, 156, 0));

        new KbImportRunner(facade, properties, context).run(arguments);

        verify(facade).importCardKb(properties);
        verify(context).close();
    }

    @Test
    void keepsTheContextOpenWhenExitAfterRunIsOff() {
        KbImportProperties properties = properties(true, false);
        when(facade.importCardKb(properties)).thenReturn(new KbImportReport(true, "label", 156, 156, 0));

        new KbImportRunner(facade, properties, context).run(arguments);

        verify(context, never()).close();
    }

    @Test
    void propagatesAFailureAndDoesNotCloseTheContextItself() {
        KbImportProperties properties = properties(false, true);
        when(facade.importCardKb(any())).thenThrow(new KbImportException("boom"));

        assertThatThrownBy(() -> new KbImportRunner(facade, properties, context).run(arguments))
                .isInstanceOf(KbImportException.class);

        verify(context, never()).close();
    }
}
