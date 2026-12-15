package vn.t3tarot.api.content.kbadmin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import vn.t3tarot.api.audit.AuditApi;
import vn.t3tarot.api.audit.AuditEntry;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.dto.response.ActivationResponse;
import vn.t3tarot.api.content.kbadmin.entity.LockedVersion;
import vn.t3tarot.api.content.kbadmin.enumeration.ContentVersionStatus;
import vn.t3tarot.api.content.kbadmin.repository.ContentVersionHotPathRepository;
import vn.t3tarot.api.content.shared.enumeration.ContentErrorCode;
import vn.t3tarot.api.common.error.ApiException;

class ActivateContentVersionTest {

    private static final int VERSION_ID = 7;
    private static final int REQUIRED = 156;
    private static final Instant NOW = Instant.parse("2026-12-03T03:00:00Z");
    private static final UUID ACTOR = UUID.fromString("5b0d6c1e-2f3a-4b8c-9d7e-0a1b2c3d4e5f");
    private static final IdempotencyKey KEY = new IdempotencyKey(UUID.randomUUID());

    private final VietnamClock clock = mock(VietnamClock.class);
    private final ContentVersionHotPathRepository versions = mock(ContentVersionHotPathRepository.class);
    private final CoverageCalculator coverage = mock(CoverageCalculator.class);
    private final AuditApi auditApi = mock(AuditApi.class);

    private ActivateContentVersion useCase;

    @BeforeEach
    void setUp() {
        useCase = new ActivateContentVersion(clock, versions, coverage, auditApi);
        when(clock.instant()).thenReturn(NOW);
        when(coverage.requiredSegmentCount()).thenReturn(REQUIRED);
        when(coverage.requiredTopics()).thenReturn(java.util.List.of(MeaningTopic.GENERAL));
        when(coverage.isComplete(REQUIRED, REQUIRED)).thenReturn(true);
        when(coverage.validPublishedCount(VERSION_ID)).thenReturn(REQUIRED);
    }

    private void givenVersion(ContentVersionStatus status) {
        when(versions.lockForUpdate(VERSION_ID)).thenReturn(Optional.of(new LockedVersion(VERSION_ID, "kb-v2", status)));
    }

    private static void assertApiError(Throwable thrown, Object expected) {
        assertThat(thrown).isInstanceOfSatisfying(
                ApiException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
    }

    @Test
    void retiresPreviousActiveActivatesTheVersionAndAuditsWithoutContent() {
        givenVersion(ContentVersionStatus.DRAFT);
        when(versions.retireActive()).thenReturn(Optional.of(5));
        when(versions.activate(VERSION_ID, NOW)).thenReturn(true);

        ActivationResponse response = useCase.execute(VERSION_ID, ACTOR, KEY);

        assertThat(response).isEqualTo(new ActivationResponse(VERSION_ID, "kb-v2", NOW, 5));
        ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditApi).record(entry.capture());
        assertThat(entry.getValue().action()).isEqualTo("KB_VERSION_ACTIVATED");
        assertThat(entry.getValue().actorId()).isEqualTo(ACTOR.toString());
        assertThat(entry.getValue().entityId()).isEqualTo(String.valueOf(VERSION_ID));
        assertThat(entry.getValue().details())
                .containsEntry("previousActiveId", "5")
                .containsEntry("requiredTopics", "GENERAL")
                .containsEntry("segmentCount", String.valueOf(REQUIRED))
                .containsEntry("idempotencyKey", KEY.toString());
    }

    @Test
    void reportsNoPreviousActiveWhenNothingWasActive() {
        givenVersion(ContentVersionStatus.DRAFT);
        when(versions.retireActive()).thenReturn(Optional.empty());
        when(versions.activate(VERSION_ID, NOW)).thenReturn(true);

        ActivationResponse response = useCase.execute(VERSION_ID, ACTOR, KEY);

        assertThat(response.previousActiveVersionId()).isNull();
    }

    @Test
    void unknownVersionIsNotFound() {
        when(versions.lockForUpdate(VERSION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, ACTOR, KEY))
                .satisfies(thrown -> assertApiError(thrown, CommonErrorCode.NOT_FOUND));
    }

    @Test
    void onlyDraftVersionsCanBeActivated() {
        givenVersion(ContentVersionStatus.ACTIVE);

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, ACTOR, KEY))
                .satisfies(thrown -> assertApiError(thrown, ContentErrorCode.CONTENT_VERSION_INVALID_TRANSITION));

        givenVersion(ContentVersionStatus.RETIRED);

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, ACTOR, KEY))
                .satisfies(thrown -> assertApiError(thrown, ContentErrorCode.CONTENT_VERSION_INVALID_TRANSITION));
        verify(versions, never()).retireActive();
    }

    @Test
    void incompleteCoverageBlocksActivationBeforeAnyWrite() {
        givenVersion(ContentVersionStatus.DRAFT);
        when(coverage.validPublishedCount(VERSION_ID)).thenReturn(REQUIRED - 1);
        when(coverage.isComplete(REQUIRED, REQUIRED - 1)).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, ACTOR, KEY))
                .satisfies(thrown -> assertApiError(thrown, ContentErrorCode.CONTENT_VERSION_INCOMPLETE));

        verify(versions, never()).retireActive();
        verify(versions, never()).activate(anyInt(), any());
        verifyNoInteractions(auditApi);
    }

    @Test
    void zeroRowsOnActivateMeansActivationConflict() {
        givenVersion(ContentVersionStatus.DRAFT);
        when(versions.retireActive()).thenReturn(Optional.empty());
        when(versions.activate(VERSION_ID, NOW)).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, ACTOR, KEY))
                .satisfies(thrown -> assertApiError(thrown, ContentErrorCode.CONTENT_VERSION_ACTIVATION_CONFLICT));

        verifyNoInteractions(auditApi);
    }

    @Test
    void uniqueIndexViolationMeansActivationConflict() {
        givenVersion(ContentVersionStatus.DRAFT);
        when(versions.retireActive()).thenReturn(Optional.empty());
        when(versions.activate(VERSION_ID, NOW)).thenThrow(new DuplicateKeyException("ux_content_version_single_active"));

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, ACTOR, KEY))
                .satisfies(thrown -> assertApiError(thrown, ContentErrorCode.CONTENT_VERSION_ACTIVATION_CONFLICT));

        verifyNoInteractions(auditApi);
    }
}
