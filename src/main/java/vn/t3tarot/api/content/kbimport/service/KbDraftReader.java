package vn.t3tarot.api.content.kbimport.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
class KbDraftReader {

    private static final String FILE_PATTERN = "general-*.json";

    private final JsonMapper jsonMapper;

    List<KbDraftFile> read(Path directory) {
        if (!Files.isDirectory(directory)) {
            throw new KbImportException("draft directory does not exist");
        }
        List<Path> files = listFiles(directory);
        if (files.isEmpty()) {
            throw new KbImportException("no draft file matches " + FILE_PATTERN);
        }
        return files.stream().map(this::parse).toList();
    }

    private List<Path> listFiles(Path directory) {
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory, FILE_PATTERN)) {
            entries.forEach(files::add);
        } catch (IOException ex) {
            throw new UncheckedIOException("cannot list draft directory", ex);
        }
        files.sort(Comparator.comparing(Path::getFileName));
        return files;
    }

    private KbDraftFile parse(Path file) {
        try {
            return jsonMapper.readValue(file.toFile(), KbDraftFile.class);
        } catch (JacksonException ex) {
            throw new KbImportException(
                    "draft file " + file.getFileName() + " is not valid JSON: " + ex.getClass().getSimpleName());
        }
    }
}
