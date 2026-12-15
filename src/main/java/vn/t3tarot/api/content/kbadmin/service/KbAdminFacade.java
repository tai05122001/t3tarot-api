package vn.t3tarot.api.content.kbadmin.service;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.web.PageQuery;
import vn.t3tarot.api.common.web.PageResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.ActivationResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.BulkTransitionResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.ContentVersionResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.CoverageResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.MeaningDetailResponse;
import vn.t3tarot.api.content.kbadmin.dto.response.MeaningSummaryResponse;
import vn.t3tarot.api.content.kbadmin.entity.BulkSelection;
import vn.t3tarot.api.content.kbadmin.entity.MeaningFilter;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningTransition;

@Slf4j
@Service
@RequiredArgsConstructor
public class KbAdminFacade {

    private final ListContentVersions listContentVersions;
    private final ViewCoverage viewCoverage;
    private final ActivateContentVersion activateContentVersion;
    private final ListMeanings listMeanings;
    private final ViewMeaning viewMeaning;
    private final TransitionMeaning transitionMeaning;
    private final TransitionMeaningsInBulk transitionMeaningsInBulk;

    public List<ContentVersionResponse> listVersions() {
        return listContentVersions.execute();
    }

    public CoverageResponse viewCoverage(int versionId) {
        return viewCoverage.execute(versionId);
    }

    public ActivationResponse activate(int versionId, UUID actorId, IdempotencyKey key) {
        ActivationResponse response = activateContentVersion.execute(versionId, actorId, key);
        log.info("kbadmin.activate versionId={} actorId={}", versionId, actorId);
        return response;
    }

    public PageResponse<MeaningSummaryResponse> listMeanings(int versionId, MeaningFilter filter, PageQuery pageQuery) {
        return listMeanings.execute(versionId, filter, pageQuery);
    }

    public MeaningDetailResponse viewMeaning(int versionId, long meaningId) {
        return viewMeaning.execute(versionId, meaningId);
    }

    public MeaningDetailResponse approve(
            int versionId, long meaningId, boolean publish, String reviewNote, UUID actorId, IdempotencyKey key) {
        MeaningTransition transition = MeaningTransition.approve(publish);
        MeaningDetailResponse response =
                transitionMeaning.execute(versionId, meaningId, transition, reviewNote, actorId, key);
        log.info("kbadmin.approve versionId={} meaningId={} actorId={} to={}",
                versionId, meaningId, actorId, transition.getToStatus());
        return response;
    }

    public MeaningDetailResponse publish(int versionId, long meaningId, UUID actorId, IdempotencyKey key) {
        MeaningDetailResponse response =
                transitionMeaning.execute(versionId, meaningId, MeaningTransition.PUBLISH, null, actorId, key);
        log.info("kbadmin.publish versionId={} meaningId={} actorId={}", versionId, meaningId, actorId);
        return response;
    }

    public BulkTransitionResponse approveInBulk(
            int versionId, BulkSelection selection, boolean publish, String reviewNote, UUID actorId, IdempotencyKey key) {
        MeaningTransition transition = MeaningTransition.approve(publish);
        BulkTransitionResponse response =
                transitionMeaningsInBulk.execute(versionId, selection, transition, reviewNote, actorId, key);
        log.info("kbadmin.approveBulk versionId={} actorId={} updated={} skipped={}",
                versionId, actorId, response.updatedCount(), response.skipped().size());
        return response;
    }

    public BulkTransitionResponse publishInBulk(
            int versionId, BulkSelection selection, UUID actorId, IdempotencyKey key) {
        BulkTransitionResponse response = transitionMeaningsInBulk.execute(
                versionId, selection, MeaningTransition.PUBLISH, null, actorId, key);
        log.info("kbadmin.publishBulk versionId={} actorId={} updated={} skipped={}",
                versionId, actorId, response.updatedCount(), response.skipped().size());
        return response;
    }
}
