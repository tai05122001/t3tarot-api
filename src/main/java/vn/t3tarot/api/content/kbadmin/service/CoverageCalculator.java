package vn.t3tarot.api.content.kbadmin.service;

import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.config.KbAdminProperties;
import vn.t3tarot.api.content.kbadmin.policy.KbAdminPolicy;
import vn.t3tarot.api.content.kbadmin.repository.KbMeaningRepository;

@Component
@RequiredArgsConstructor
class CoverageCalculator {

    private final KbAdminProperties properties;
    private final KbMeaningRepository meanings;

    List<MeaningTopic> requiredTopics() {
        return properties.requiredTopics().stream().sorted(Comparator.naturalOrder()).toList();
    }

    int requiredSegmentCount() {
        return meanings.countCards() * KbAdminPolicy.ORIENTATIONS_PER_CARD * properties.requiredTopics().size();
    }

    int validPublishedCount(int versionId) {
        return meanings.countValidPublished(versionId, properties.requiredTopics());
    }

    boolean isComplete(int requiredSegmentCount, int validPublishedCount) {
        return requiredSegmentCount > 0 && validPublishedCount == requiredSegmentCount;
    }
}
