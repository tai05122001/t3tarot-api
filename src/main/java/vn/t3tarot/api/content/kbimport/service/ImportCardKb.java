package vn.t3tarot.api.content.kbimport.service;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.t3tarot.api.content.kbimport.config.KbImportProperties;
import vn.t3tarot.api.content.kbimport.dto.response.KbImportReport;
import vn.t3tarot.api.content.kbimport.repository.KbImportHotPathRepository;
import vn.t3tarot.api.content.kbimport.repository.KbImportHotPathRepository.ContentVersionRow;

@Slf4j
@Component
@RequiredArgsConstructor
@Transactional
class ImportCardKb {

    private static final String DRAFT_STATUS = "DRAFT";

    private final KbDraftReader reader;
    private final KbDraftValidator validator;
    private final KbImportHotPathRepository repository;
    private final JsonMapper jsonMapper;

    KbImportReport execute(KbImportProperties options) {
        List<KbDraftFile> files = reader.read(Path.of(options.directory()));
        List<MeaningDraft> drafts = validator.validate(files, repository.findCardCodes());
        String label = options.contentVersionLabel();
        KbImportReport report = options.dryRun() ? simulate(label, drafts) : write(label, drafts);
        log.info(
                "kb-import dryRun={} contentVersion={} total={} added={} skipped={}",
                report.dryRun(), report.contentVersionLabel(), report.total(), report.added(), report.skipped());
        return report;
    }

    private KbImportReport simulate(String label, List<MeaningDraft> drafts) {
        int existing = repository.findContentVersion(label)
                .map(version -> countExisting(version, label))
                .orElse(0);
        return new KbImportReport(true, label, drafts.size(), drafts.size() - existing, existing);
    }

    private int countExisting(ContentVersionRow version, String label) {
        requireDraft(version, label);
        return repository.countGeneralMeanings(version.id());
    }

    private KbImportReport write(String label, List<MeaningDraft> drafts) {
        repository.insertDraftContentVersionIfAbsent(label);
        ContentVersionRow version = repository.findContentVersion(label)
                .orElseThrow(() -> new KbImportException("content version could not be created"));
        requireDraft(version, label);
        int added = 0;
        for (MeaningDraft draft : drafts) {
            if (insert(version.id(), draft)) {
                added++;
            }
        }
        return new KbImportReport(false, label, drafts.size(), added, drafts.size() - added);
    }

    private boolean insert(int contentVersionId, MeaningDraft draft) {
        List<Map<String, String>> senses = draft.senses().stream()
                .map(sense -> Map.of("type", sense.type().name(), "meaning", sense.meaning()))
                .toList();
        return repository.insertDraftMeaningIfAbsent(
                contentVersionId,
                draft.cardId(),
                draft.orientation().name(),
                jsonMapper.writeValueAsString(draft.keywords()),
                draft.body(),
                jsonMapper.writeValueAsString(senses),
                draft.draftedBy());
    }

    private void requireDraft(ContentVersionRow version, String label) {
        if (!DRAFT_STATUS.equals(version.status())) {
            throw new KbImportException("content version " + label + " is " + version.status() + ", not DRAFT");
        }
    }
}
