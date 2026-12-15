package vn.t3tarot.api.content.kbimport.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

class KbDraftReaderTest {

    private final KbDraftReader reader = new KbDraftReader(JsonMapper.builder().build());

    @TempDir
    private Path directory;

    private void copySample(String fileName) throws IOException {
        try (InputStream sample = new ClassPathResource(KbDraftFixture.SAMPLE_RESOURCE).getInputStream()) {
            Files.copy(sample, directory.resolve(fileName));
        }
    }

    @Test
    void readsOnlyGeneralJsonFilesInNameOrderAndIgnoresUnknownFields() throws IOException {
        copySample("general-b.json");
        copySample("general-a.json");
        Files.writeString(directory.resolve("other.json"), "not json at all");
        Files.writeString(directory.resolve("general-notes.txt"), "not json at all");

        List<KbDraftFile> files = reader.read(directory);

        assertThat(files).hasSize(2);
        KbDraftFile file = files.getFirst();
        assertThat(file.topic()).isEqualTo("GENERAL");
        assertThat(file.status()).isEqualTo("DRAFT");
        assertThat(file.draftedBy()).isEqualTo("ai-draft");
        assertThat(file.cards()).hasSize(1);
        assertThat(file.cards().getFirst().upright().senses().getFirst().summaryVi()).isEqualTo("Nghia cot loi mau.");
    }

    @Test
    void failsWhenTheDirectoryDoesNotExist() {
        assertThatThrownBy(() -> reader.read(directory.resolve("absent")))
                .isInstanceOf(KbImportException.class)
                .hasMessage("draft directory does not exist");
    }

    @Test
    void failsWhenNoFileMatches() throws IOException {
        Files.writeString(directory.resolve("other.json"), "{}");

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(KbImportException.class)
                .hasMessage("no draft file matches general-*.json");
    }

    @Test
    void failsWithoutEchoingFileContentWhenJsonIsMalformed() throws IOException {
        Files.writeString(directory.resolve("general-bad.json"), "{ \"topic\": SECRET-CONTENT");

        assertThatThrownBy(() -> reader.read(directory))
                .isInstanceOf(KbImportException.class)
                .hasMessageContaining("general-bad.json")
                .hasMessageNotContaining("SECRET-CONTENT");
    }
}
