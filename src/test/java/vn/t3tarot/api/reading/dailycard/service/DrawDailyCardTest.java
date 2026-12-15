package vn.t3tarot.api.reading.dailycard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.t3tarot.api.audit.AuditActorType;
import vn.t3tarot.api.audit.AuditApi;
import vn.t3tarot.api.audit.AuditEntry;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.random.UuidV7Generator;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.content.ActiveContentView;
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.CardView;
import vn.t3tarot.api.content.ContentApi;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.dailycard.entity.DailyCardDraw;
import vn.t3tarot.api.reading.dailycard.entity.DailyReading;
import vn.t3tarot.api.reading.dailycard.entity.DrawnCard;
import vn.t3tarot.api.reading.dailycard.entity.NewDailyReading;
import vn.t3tarot.api.reading.shared.entity.UserSettings;
import vn.t3tarot.api.reading.dailycard.repository.ReadingHotPathRepository;
import vn.t3tarot.api.reading.shared.repository.UserSettingsRepository;
import vn.t3tarot.api.reading.shared.enumeration.ReadingErrorCode;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;

class DrawDailyCardTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final UUID KEY_VALUE = UUID.fromString("8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10");
    private static final IdempotencyKey KEY = new IdempotencyKey(KEY_VALUE);
    private static final Instant LAST_MILLI_OF_DAY = Instant.parse("2026-11-21T16:59:59.999Z");
    private static final LocalDate DAY = LocalDate.of(2026, 11, 21);
    private static final ActiveContentView CONTENT = new ActiveContentView("rws", 7);
    private static final UserSettings BLOCKED_SETTINGS = new UserSettings(ReversalMode.BLOCKED, 7);

    private final UserSettingsRepository userSettings = mock(UserSettingsRepository.class);
    private final ReadingHotPathRepository readings = mock(ReadingHotPathRepository.class);
    private final CardDrawer cardDrawer = mock(CardDrawer.class);
    private final ContentApi contentApi = mock(ContentApi.class);
    private final AuditApi auditApi = mock(AuditApi.class);
    private final VietnamClock clock = new VietnamClock(Clock.fixed(LAST_MILLI_OF_DAY, ZoneOffset.UTC));
    private final DrawDailyCard drawDailyCard = new DrawDailyCard(
            clock,
            new UuidV7Generator(clock, new SecureRandom()),
            userSettings,
            readings,
            cardDrawer,
            contentApi,
            auditApi);

    private static DailyReading existingReading() {
        return new DailyReading(UUID.randomUUID(), DAY, ReadingStatus.DRAWN, 16, true);
    }

    @Nested
    class WhenTheDailyCardWasAlreadyDrawn {

        @Test
        void returnsItWithoutDrawingOrWritingAnything() {
            DailyReading existing = existingReading();
            when(userSettings.findActive(USER_A)).thenReturn(Optional.of(BLOCKED_SETTINGS));
            when(readings.findDaily(USER_A, DAY)).thenReturn(Optional.of(existing));
            when(contentApi.findCard(16)).thenReturn(Optional.of(new CardView(16, "THE_TOWER")));

            DailyCardDraw draw = drawDailyCard.execute(USER_A, KEY);

            assertThat(draw.isCreated()).isFalse();
            assertThat(draw.response().readingId()).isEqualTo(existing.readingId());
            assertThat(draw.response().card().code()).isEqualTo("THE_TOWER");
            assertThat(draw.response().card().isReversed()).isTrue();
            verifyNoInteractions(cardDrawer, auditApi);
            verify(readings, never()).insertDailyIfAbsent(any());
            verify(contentApi, never()).findActiveContent();
        }
    }

    @Nested
    class WhenTheUserCannotDraw {

        @Test
        void refusesAnAccountThatIsNotActiveBeforeTouchingAnythingElse() {
            when(userSettings.findActive(USER_A)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> drawDailyCard.execute(USER_A, KEY))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode().code())
                            .isEqualTo("error.auth.forbidden"));
            verifyNoInteractions(readings, cardDrawer, contentApi, auditApi);
        }
    }

    @Nested
    class WhenContentIsNotReady {

        @Test
        void refusesWithoutDrawingWhenNoContentIsActive() {
            when(userSettings.findActive(USER_A)).thenReturn(Optional.of(BLOCKED_SETTINGS));
            when(readings.findDaily(USER_A, DAY)).thenReturn(Optional.empty());
            when(contentApi.findActiveContent()).thenReturn(Optional.empty());

            assertThatThrownBy(() -> drawDailyCard.execute(USER_A, KEY))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode().code())
                            .isEqualTo("error.daily_card.content_unavailable"));
            verifyNoInteractions(cardDrawer, auditApi);
        }

        @Test
        void refusesWithoutWritingWhenTheDrawnOrientationHasNoPublishedMeaning() {
            when(userSettings.findActive(USER_A)).thenReturn(Optional.of(BLOCKED_SETTINGS));
            when(readings.findDaily(USER_A, DAY)).thenReturn(Optional.empty());
            when(contentApi.findActiveContent()).thenReturn(Optional.of(CONTENT));
            when(cardDrawer.draw(ReversalMode.BLOCKED)).thenReturn(new DrawnCard(40, true));
            when(contentApi.hasPublishedMeaning(7, 40, CardOrientation.REVERSED, MeaningTopic.GENERAL))
                    .thenReturn(false);

            assertThatThrownBy(() -> drawDailyCard.execute(USER_A, KEY))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode().code())
                            .isEqualTo("error.daily_card.content_unavailable"));
            verify(readings, never()).insertDailyIfAbsent(any());
            verify(readings, never()).insertDailyCard(any(), any(), any(), any());
            verifyNoInteractions(auditApi);
        }

        @Test
        void propagatesTheRefusalOfTheDrawerWithoutWriting() {
            when(userSettings.findActive(USER_A))
                    .thenReturn(Optional.of(new UserSettings(ReversalMode.OPPOSITE, 7)));
            when(readings.findDaily(USER_A, DAY)).thenReturn(Optional.empty());
            when(contentApi.findActiveContent()).thenReturn(Optional.of(CONTENT));
            when(cardDrawer.draw(ReversalMode.OPPOSITE))
                    .thenThrow(new ApiException(ReadingErrorCode.DAILY_CARD_REVERSAL_MODE_UNSUPPORTED));

            assertThatThrownBy(() -> drawDailyCard.execute(USER_A, KEY)).isInstanceOf(ApiException.class);
            verify(readings, never()).insertDailyIfAbsent(any());
            verifyNoInteractions(auditApi);
        }
    }

    @Nested
    class WhenDrawingANewCard {

        private void givenReadyToDraw(DrawnCard drawn, CardOrientation orientation) {
            when(userSettings.findActive(USER_A)).thenReturn(Optional.of(new UserSettings(ReversalMode.BLOCKED, 30)));
            when(readings.findDaily(USER_A, DAY)).thenReturn(Optional.empty());
            when(contentApi.findActiveContent()).thenReturn(Optional.of(CONTENT));
            when(cardDrawer.draw(ReversalMode.BLOCKED)).thenReturn(drawn);
            when(contentApi.hasPublishedMeaning(7, drawn.cardId(), orientation, MeaningTopic.GENERAL))
                    .thenReturn(true);
            when(contentApi.findCard(drawn.cardId())).thenReturn(Optional.of(new CardView(drawn.cardId(), "THE_TOWER")));
        }

        @Test
        void storesTheReadingWithItsSnapshotUsingOneTimePointAndAuditsIt() {
            DrawnCard drawn = new DrawnCard(16, false);
            givenReadyToDraw(drawn, CardOrientation.UPRIGHT);
            when(readings.insertDailyIfAbsent(any())).thenAnswer(call -> Optional.of(call.<NewDailyReading>getArgument(0).id()));

            DailyCardDraw draw = drawDailyCard.execute(USER_A, KEY);

            ArgumentCaptor<NewDailyReading> stored = ArgumentCaptor.forClass(NewDailyReading.class);
            verify(readings).insertDailyIfAbsent(stored.capture());
            NewDailyReading reading = stored.getValue();
            assertThat(reading.userId()).isEqualTo(USER_A);
            assertThat(reading.drawDate()).isEqualTo(DAY);
            assertThat(reading.drawnAt()).isEqualTo(LAST_MILLI_OF_DAY);
            assertThat(reading.questionExpiresAt()).isEqualTo(LAST_MILLI_OF_DAY.plusSeconds(30 * 86_400L));
            assertThat(reading.reversalMode()).isEqualTo(ReversalMode.BLOCKED);
            assertThat(reading.deckId()).isEqualTo("rws");
            assertThat(reading.contentVersionId()).isEqualTo(7);
            assertThat(reading.idempotencyKey()).isEqualTo(KEY_VALUE);
            verify(readings).insertDailyCard(reading.id(), drawn, "rws", LAST_MILLI_OF_DAY);

            ArgumentCaptor<AuditEntry> audit = ArgumentCaptor.forClass(AuditEntry.class);
            verify(auditApi).record(audit.capture());
            assertThat(audit.getValue().actorType()).isEqualTo(AuditActorType.USER);
            assertThat(audit.getValue().actorId()).isEqualTo(USER_A.toString());
            assertThat(audit.getValue().action()).isEqualTo("DRAW_CREATED");
            assertThat(audit.getValue().entityType()).isEqualTo("READING");
            assertThat(audit.getValue().entityId()).isEqualTo(reading.id().toString());
            assertThat(audit.getValue().details()).isEqualTo(Map.of("kind", "DAILY"));

            assertThat(draw.isCreated()).isTrue();
            assertThat(draw.response().readingId()).isEqualTo(reading.id());
            assertThat(draw.response().status()).isEqualTo(ReadingStatus.DRAWN);
            assertThat(draw.response().drawDate()).isEqualTo(DAY);
            assertThat(draw.response().card().id()).isEqualTo(16);
            assertThat(draw.response().card().isReversed()).isFalse();
        }

        @Test
        void checksTheReversedMeaningWhenTheCardWasDrawnReversed() {
            givenReadyToDraw(new DrawnCard(5, true), CardOrientation.REVERSED);
            when(readings.insertDailyIfAbsent(any())).thenAnswer(call -> Optional.of(call.<NewDailyReading>getArgument(0).id()));

            drawDailyCard.execute(USER_A, KEY);

            verify(contentApi).hasPublishedMeaning(7, 5, CardOrientation.REVERSED, MeaningTopic.GENERAL);
        }

        @Test
        void returnsTheWinnerWithoutWritingMoreWhenAnotherRequestInsertedFirst() {
            givenReadyToDraw(new DrawnCard(16, false), CardOrientation.UPRIGHT);
            DailyReading winner = new DailyReading(UUID.randomUUID(), DAY, ReadingStatus.DRAWN, 22, true);
            when(readings.findDaily(USER_A, DAY)).thenReturn(Optional.empty(), Optional.of(winner));
            when(readings.insertDailyIfAbsent(any())).thenReturn(Optional.empty());
            when(contentApi.findCard(22)).thenReturn(Optional.of(new CardView(22, "ACE_OF_WANDS")));

            DailyCardDraw draw = drawDailyCard.execute(USER_A, KEY);

            assertThat(draw.isCreated()).isFalse();
            assertThat(draw.response().readingId()).isEqualTo(winner.readingId());
            assertThat(draw.response().card().id()).isEqualTo(22);
            verify(readings, never()).insertDailyCard(any(), any(), any(), any());
            verifyNoInteractions(auditApi);
        }

        @Test
        void reportsKeyReuseWhenTheInsertConflictedButNoReadingExistsForToday() {
            givenReadyToDraw(new DrawnCard(16, false), CardOrientation.UPRIGHT);
            when(readings.insertDailyIfAbsent(any())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> drawDailyCard.execute(USER_A, KEY))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode().code())
                            .isEqualTo("error.idempotency_key.is_reused"));
            verify(readings, never()).insertDailyCard(any(), any(), any(), any());
            verifyNoInteractions(auditApi);
        }

        @Test
        void failsWithInternalErrorWhenTheCardIsMissingFromTheCatalog() {
            DrawnCard drawn = new DrawnCard(16, false);
            givenReadyToDraw(drawn, CardOrientation.UPRIGHT);
            when(contentApi.findCard(16)).thenReturn(Optional.empty());
            when(readings.insertDailyIfAbsent(any())).thenAnswer(call -> Optional.of(call.<NewDailyReading>getArgument(0).id()));

            assertThatThrownBy(() -> drawDailyCard.execute(USER_A, KEY))
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode().code())
                            .isEqualTo("error.server.internal"));
            verify(readings).insertDailyCard(any(), eq(drawn), eq("rws"), any());
        }
    }
}
