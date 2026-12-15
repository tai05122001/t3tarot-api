package vn.t3tarot.api.content.kbadmin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.content.kbadmin.config.KbAdminProperties;
import vn.t3tarot.api.content.kbadmin.dto.response.BulkTransitionResponse;
import vn.t3tarot.api.content.kbadmin.entity.BulkSelection;
import vn.t3tarot.api.content.kbadmin.entity.MeaningFilter;
import vn.t3tarot.api.content.kbadmin.entity.MeaningRef;
import vn.t3tarot.api.content.kbadmin.entity.MeaningState;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningStatus;
import vn.t3tarot.api.content.kbadmin.enumeration.MeaningTransition;
import vn.t3tarot.api.content.kbadmin.repository.KbMeaningHotPathRepository;
import vn.t3tarot.api.content.shared.enumeration.ContentErrorCode;

class TransitionMeaningsInBulkTest {

    private static final int VERSION_ID = 3;
    private static final int SENSITIVE_CARD = 13;
    private static final int BULK_MAX = 5;
    private static final Instant NOW = Instant.parse("2026-12-03T03:00:00Z");
    private static final UUID ACTOR = UUID.fromString("5b0d6c1e-2f3a-4b8c-9d7e-0a1b2c3d4e5f");
    private static final IdempotencyKey KEY = new IdempotencyKey(UUID.randomUUID());
    private static final MeaningFilter ANY = new MeaningFilter(null, null, null, null);

    private final VietnamClock clock = mock(VietnamClock.class);
    private final ContentVersionGuard versionGuard = mock(ContentVersionGuard.class);
    private final KbMeaningHotPathRepository hotPath = mock(KbMeaningHotPathRepository.class);
    private final MeaningAuditTrail auditTrail = mock(MeaningAuditTrail.class);

    private TransitionMeaningsInBulk useCase;

    @BeforeEach
    void setUp() {
        KbAdminProperties properties =
                new KbAdminProperties(Set.of(MeaningTopic.GENERAL), BULK_MAX, Set.of(SENSITIVE_CARD));
        useCase = new TransitionMeaningsInBulk(clock, properties, versionGuard, hotPath, auditTrail);
        when(clock.instant()).thenReturn(NOW);
    }

    private static MeaningRef ref(long id, int cardId) {
        return new MeaningRef(id, cardId, CardOrientation.UPRIGHT, MeaningTopic.GENERAL);
    }

    private static void assertApiError(Throwable thrown, Object expected) {
        assertThat(thrown).isInstanceOfSatisfying(
                ApiException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
    }

    @Test
    void byIdsReportsEachSkippedIdWithItsOwnReason() {
        when(hotPath.transitionByIds(eq(VERSION_ID), anyCollection(), eq(MeaningTransition.APPROVE), any(), eq(Set.of(SENSITIVE_CARD))))
                .thenReturn(List.of(ref(1, 22)));
        when(hotPath.findStates(eq(VERSION_ID), anyCollection()))
                .thenReturn(List.of(
                        new MeaningState(1, 22, MeaningStatus.DRAFT),
                        new MeaningState(2, 22, MeaningStatus.REVIEWED),
                        new MeaningState(3, SENSITIVE_CARD, MeaningStatus.DRAFT),
                        new MeaningState(4, SENSITIVE_CARD, MeaningStatus.REVIEWED)));

        BulkTransitionResponse response = useCase.execute(
                VERSION_ID, BulkSelection.of(List.of(1L, 2L, 3L, 4L, 99L), null), MeaningTransition.APPROVE, null, ACTOR, KEY);

        assertThat(response.updatedCount()).isEqualTo(1);
        assertThat(response.updatedIds()).containsExactly(1L);
        assertThat(response.hasMore()).isFalse();
        assertThat(response.skipped().stream().collect(Collectors.toMap(s -> s.meaningId(), s -> s.code())))
                .containsEntry(2L, ContentErrorCode.CARD_MEANING_INVALID_TRANSITION.code())
                .containsEntry(3L, ContentErrorCode.CARD_MEANING_REQUIRES_INDIVIDUAL_REVIEW.code())
                .containsEntry(4L, ContentErrorCode.CARD_MEANING_INVALID_TRANSITION.code())
                .containsEntry(99L, CommonErrorCode.NOT_FOUND.code())
                .hasSize(4);
        verify(auditTrail).recordTransition(
                eq(VERSION_ID), eq(ref(1, 22)), eq(MeaningTransition.APPROVE), eq(ACTOR), eq(KEY), eq(true));
    }

    @Test
    void byIdsWithEverythingUpdatedHasNoSkippedAndNoStateLookup() {
        when(hotPath.transitionByIds(eq(VERSION_ID), anyCollection(), any(), any(), anyCollection()))
                .thenReturn(List.of(ref(2, 22), ref(1, 22)));

        BulkTransitionResponse response = useCase.execute(
                VERSION_ID, BulkSelection.of(List.of(1L, 2L), null), MeaningTransition.APPROVE, null, ACTOR, KEY);

        assertThat(response.updatedIds()).containsExactly(1L, 2L);
        assertThat(response.skipped()).isEmpty();
        verify(hotPath, never()).findStates(anyInt(), anyCollection());
    }

    @Test
    void publishDoesNotReserveSensitiveCards() {
        when(hotPath.transitionByIds(eq(VERSION_ID), anyCollection(), eq(MeaningTransition.PUBLISH), any(), eq(Set.of())))
                .thenReturn(List.of(ref(1, SENSITIVE_CARD)));

        BulkTransitionResponse response = useCase.execute(
                VERSION_ID, BulkSelection.of(List.of(1L), null), MeaningTransition.PUBLISH, null, ACTOR, KEY);

        assertThat(response.updatedCount()).isEqualTo(1);
    }

    @Test
    void byFilterListsReservedMeaningsAsSkippedAndReportsHasMore() {
        when(hotPath.transitionByFilter(
                        eq(VERSION_ID), any(), eq(MeaningTransition.APPROVE_AND_PUBLISH), any(), eq(Set.of(SENSITIVE_CARD)), eq(BULK_MAX)))
                .thenReturn(List.of(ref(5, 1), ref(6, 2)));
        when(hotPath.findMatching(eq(VERSION_ID), any(), eq(MeaningStatus.DRAFT), eq(Set.of(SENSITIVE_CARD))))
                .thenReturn(List.of(ref(70, SENSITIVE_CARD)));
        when(hotPath.existsMatching(eq(VERSION_ID), any(), eq(MeaningStatus.DRAFT), eq(Set.of(SENSITIVE_CARD))))
                .thenReturn(true);

        BulkTransitionResponse response = useCase.execute(
                VERSION_ID, BulkSelection.of(null, ANY), MeaningTransition.APPROVE_AND_PUBLISH, "note", ACTOR, KEY);

        assertThat(response.updatedCount()).isEqualTo(2);
        assertThat(response.hasMore()).isTrue();
        assertThat(response.skipped()).singleElement().satisfies(skipped -> {
            assertThat(skipped.meaningId()).isEqualTo(70L);
            assertThat(skipped.code()).isEqualTo(ContentErrorCode.CARD_MEANING_REQUIRES_INDIVIDUAL_REVIEW.code());
        });
    }

    @Test
    void rejectsSelectionWithBothModesBeforeTouchingTheDatabase() {
        assertThatThrownBy(() -> useCase.execute(
                        VERSION_ID, BulkSelection.of(List.of(1L), ANY), MeaningTransition.APPROVE, null, ACTOR, KEY))
                .satisfies(thrown -> assertApiError(thrown, CommonErrorCode.INVALID_PARAM));

        verifyNoInteractions(versionGuard, hotPath, auditTrail);
    }

    @Test
    void rejectsSelectionWithNeitherMode() {
        assertThatThrownBy(() -> useCase.execute(
                        VERSION_ID, BulkSelection.of(null, null), MeaningTransition.APPROVE, null, ACTOR, KEY))
                .satisfies(thrown -> assertApiError(thrown, CommonErrorCode.INVALID_PARAM));
    }

    @Test
    void rejectsMoreIdsThanTheConfiguredMaximumButAcceptsExactlyTheMaximum() {
        Set<Long> tooMany = LongStream.rangeClosed(1, BULK_MAX + 1).boxed().collect(Collectors.toSet());

        assertThatThrownBy(() -> useCase.execute(
                        VERSION_ID, BulkSelection.of(tooMany, null), MeaningTransition.APPROVE, null, ACTOR, KEY))
                .satisfies(thrown -> assertApiError(thrown, CommonErrorCode.INVALID_PARAM));

        Set<Long> exactly = LongStream.rangeClosed(1, BULK_MAX).boxed().collect(Collectors.toSet());
        when(hotPath.transitionByIds(eq(VERSION_ID), anyCollection(), any(), any(), anyCollection()))
                .thenReturn(List.of());
        when(hotPath.findStates(eq(VERSION_ID), anyCollection())).thenReturn(List.of());

        BulkTransitionResponse response = useCase.execute(
                VERSION_ID, BulkSelection.of(exactly, null), MeaningTransition.APPROVE, null, ACTOR, KEY);

        assertThat(response.updatedCount()).isZero();
        assertThat(response.skipped()).hasSize(BULK_MAX);
    }

    @Test
    void notEditableVersionStopsTheCall() {
        org.mockito.Mockito.doThrow(new ApiException(ContentErrorCode.CONTENT_VERSION_NOT_EDITABLE))
                .when(versionGuard)
                .requireEditable(VERSION_ID);

        assertThatThrownBy(() -> useCase.execute(
                        VERSION_ID, BulkSelection.of(null, ANY), MeaningTransition.APPROVE, null, ACTOR, KEY))
                .satisfies(thrown -> assertApiError(thrown, ContentErrorCode.CONTENT_VERSION_NOT_EDITABLE));

        verifyNoInteractions(hotPath, auditTrail);
    }
}
