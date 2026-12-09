package vn.t3tarot.api.content.kbimport.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

final class KbDraftFixture {

    static final String SAMPLE_RESOURCE = "kb-import/general-sample.json";
    static final String MAJOR_FILE = "general-major.json";
    static final String MINOR_FILE = "general-minor.json";
    static final String SAMPLE_FIRST_BODY = "Doan mau thuan thang.";
    static final String REVIEWER_NOTE = "SECRET-REVIEWER-NOTE";

    private static final int LAST_MAJOR_ID = 21;

    private final JsonMapper jsonMapper;
    private final Path directory;
    private final ObjectNode major;
    private final ObjectNode minor;

    KbDraftFixture(JsonMapper jsonMapper, Map<Integer, String> cardCodes, Path directory) throws IOException {
        this.jsonMapper = jsonMapper;
        this.directory = directory;
        JsonNode sample = readSample(jsonMapper);
        JsonNode templateCard = sample.get("cards").get(0);
        this.major = emptyFile(sample);
        this.minor = emptyFile(sample);
        cardCodes.forEach((id, code) -> {
            ObjectNode card = (ObjectNode) templateCard.deepCopy();
            card.put("id", id);
            card.put("code", code);
            ((ArrayNode) (id <= LAST_MAJOR_ID ? major : minor).get("cards")).add(card);
        });
    }

    static JsonNode readSample(JsonMapper jsonMapper) throws IOException {
        try (InputStream input = new ClassPathResource(SAMPLE_RESOURCE).getInputStream()) {
            return jsonMapper.readTree(input);
        }
    }

    private static ObjectNode emptyFile(JsonNode sample) {
        ObjectNode file = (ObjectNode) sample.deepCopy();
        file.putArray("cards");
        return file;
    }

    ObjectNode majorFile() {
        return major;
    }

    ObjectNode minorFile() {
        return minor;
    }

    ObjectNode minorCard(int index) {
        return (ObjectNode) minor.get("cards").get(index);
    }

    Path write() throws IOException {
        Files.createDirectories(directory);
        jsonMapper.writeValue(directory.resolve(MAJOR_FILE).toFile(), major);
        jsonMapper.writeValue(directory.resolve(MINOR_FILE).toFile(), minor);
        return directory;
    }
}
