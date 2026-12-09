package vn.t3tarot.api.content.kbadmin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.config.KbAdminProperties;
import vn.t3tarot.api.content.kbadmin.dto.response.MeaningDetailResponse;
import vn.t3tarot.api.content.kbadmin.entity.MeaningDetail;
import vn.t3tarot.api.content.kbadmin.entity.MeaningRef;
import vn.t3tarot.api.content.kbadmin.entity.MeaningState;
import vn.t3tarot.api.content.kbadmin.entity.TransitionStamp;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningTransition;
import vn.t3tarot.api.content.kbadmin.repository.KbMeaningHotPathRepository;
import vn.t3tarot.api.content.kbadmin.repository.KbMeaningRepository;
import vn.t3tarot.api.content.shared.enumeration.ContentErrorCode;

class TransitionMeaningTest {

    private static final int VERSION_ID = 3;
    private static final long MEANING_ID = 42L;
    private static final int PLAIN_CARD = 22;
    private static final int SENSITIVE_CARD = 13;
    private static final Instant NOW = Instant.parse("2026-12-03T03:00:00Z");
    private static final UUID ACTOR = UUID.fromString("5b0d6c1e-2f3a-4b8c-9d7e-0a1b2c3d4e5f");
    private static final IdempotencyKey KEY = new IdempotencyKey(UUID.randomUUID());

    private final VietnamClock clock = mock(VietnamClock.class);
    private final ContentVersionGuard versionGuard = mock(ContentVersionGuard.class);
    private final KbMeaningHotPathRepository hotPath = mock(KbMeaningHotPathRepository.class);
    private final KbMeaningRepository reader = mock(KbMeaningRepository.class);
    private final MeaningAuditTrail auditTrail = mock(MeaningAuditTrail.class);
    private final MeaningResponseMapper mapper = mock(MeaningResponseMapper.class);
    private final MeaningDetailResponse response = mock(MeaningDetailResponse.class);

    private TransitionMeaning useCase;

    @BeforeEach
    void setUp() {
        KbAdminProperties properties =
                new KbAdminProperties(Set.of(MeaningTopic.GENERAL), 50, Set.of(SENSITIVE_CARD));
        useCase = new TransitionMeaning(clock, properties, versionGuard, hotPath, reader, auditTrail, mapper);
        when(clock.instant()).thenReturn(NOW);
    }

    private void givenMeaning(int cardId) {
        when(hotPath.findState(VERSION_ID, MEANING_ID))
                .thenReturn(Optional.of(new MeaningState(MEANING_ID, cardId, MeaningStatus.DRAFT)));
    }

    private void givenUpdateSucceeds(int cardId) {
        MeaningRef ref = new MeaningRef(MEANING_ID, cardId, CardOrientation.UPRIGHT, MeaningTopic.GENERAL);
        when(hotPath.transitionByIds(eq(VERSION_ID), anyCollection(), any(), any(), anyCollection()))
                .thenReturn(List.of(ref));
        MeaningDetail detail = mock(MeaningDetail.class);
        when(reader.find(VERSION_ID, MEANING_ID)).thenReturn(Optional.of(detail));
        when(mapper.detail(detail)).thenReturn(response);
    }

    @Test
    void stampsReviewerTimeAndTrimmedNoteThenAuditsAndReturnsFreshDetail() {
        givenMeaning(PLAIN_CARD);
        givenUpdateSucceeds(PLAIN_CARD);

        MeaningDetailResponse result =
                useCase.execute(VERSION_ID, MEANING_ID, MeaningTransition.APPROVE, "  ok  ", ACTOR, KEY);

        assertThat(result).isSameAs(response);
        ArgumentCaptor<TransitionStamp> stamp = ArgumentCaptor.forClass(TransitionStamp.class);
        verify(hotPath).transitionByIds(
                eq(VERSION_ID), eq(List.of(MEANING_ID)), eq(MeaningTransition.APPROVE), stamp.capture(), eq(List.of()));
        assertThat(stamp.getValue()).isEqualTo(new TransitionStamp(ACTOR.toString(), NOW, "ok"));
        verify(auditTrail).recordTransition(
                eq(VERSION_ID), any(MeaningRef.class), eq(MeaningTransition.APPROVE), eq(ACTOR), eq(KEY), eq(false));
    }

    @Test
    void sensitiveCardNeedsANoteWhenApproving() {
        givenMeaning(SENSITIVE_CARD);

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, MEANING_ID, MeaningTransition.APPROVE, "   ", ACTOR, KEY))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(ContentErrorCode.CARD_MEANING_REVIEW_NOTE_REQUIRED));

        verify(hotPath, never()).transitionByIds(any(Integer.class), anyCollection(), any(), any(), anyCollection());
        verifyNoInteractions(auditTrail);
    }

    @Test
    void sensitiveCardPublishNeedsNoNote() {
        givenMeaning(SENSITIVE_CARD);
        givenUpdateSucceeds(SENSITIVE_CARD);

        MeaningDetailResponse result =
                useCase.execute(VERSION_ID, MEANING_ID, MeaningTransition.PUBLISH, null, ACTOR, KEY);

        assertThat(result).isSameAs(response);
    }

    @Test
    void sensitiveCardApprovesWhenNoteIsGiven() {
        givenMeaning(SENSITIVE_CARD);
        givenUpdateSucceeds(SENSITIVE_CARD);

        MeaningDetailResponse result = useCase.execute(
                VERSION_ID, MEANING_ID, MeaningTransition.APPROVE_AND_PUBLISH, "reviewed carefully", ACTOR, KEY);

        assertThat(result).isSameAs(response);
    }

    @Test
    void unknownMeaningIsNotFound() {
        when(hotPath.findState(VERSION_ID, MEANING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, MEANING_ID, MeaningTransition.APPROVE, null, ACTOR, KEY))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(CommonErrorCode.NOT_FOUND));
    }

    @Test
    void zeroUpdatedRowsMeansInvalidTransitionAndNoAudit() {
        givenMeaning(PLAIN_CARD);
        when(hotPath.transitionByIds(eq(VERSION_ID), anyCollection(), any(), any(), anyCollection()))
                .thenReturn(List.of());

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, MEANING_ID, MeaningTransition.APPROVE, null, ACTOR, KEY))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(ContentErrorCode.CARD_MEANING_INVALID_TRANSITION));

        verifyNoInteractions(auditTrail);
    }

    @Test
    void meaningVanishingAfterUpdateIsInternalError() {
        givenMeaning(PLAIN_CARD);
        MeaningRef ref = new MeaningRef(MEANING_ID, PLAIN_CARD, CardOrientation.UPRIGHT, MeaningTopic.GENERAL);
        when(hotPath.transitionByIds(eq(VERSION_ID), anyCollection(), any(), any(), anyCollection()))
                .thenReturn(List.of(ref));
        when(reader.find(VERSION_ID, MEANING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, MEANING_ID, MeaningTransition.APPROVE, null, ACTOR, KEY))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(CommonErrorCode.INTERNAL));
    }

    @Test
    void notEditableVersionStopsBeforeAnyRead() {
        org.mockito.Mockito.doThrow(new ApiException(ContentErrorCode.CONTENT_VERSION_NOT_EDITABLE))
                .when(versionGuard)
                .requireEditable(VERSION_ID);

        assertThatThrownBy(() -> useCase.execute(VERSION_ID, MEANING_ID, MeaningTransition.APPROVE, null, ACTOR, KEY))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(ContentErrorCode.CONTENT_VERSION_NOT_EDITABLE));

        verify(hotPath, never()).findState(any(Integer.class), anyLong());
    }
}
