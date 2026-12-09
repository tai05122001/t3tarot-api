package vn.t3tarot.api.reading.spread.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import vn.t3tarot.api.audit.AuditActorType;
import vn.t3tarot.api.audit.AuditApi;
import vn.t3tarot.api.audit.AuditEntry;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.common.random.UuidV7Generator;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.content.ActiveContentView;
import vn.t3tarot.api.content.CardView;
import vn.t3tarot.api.content.ContentApi;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.credit.CreditApi;
import vn.t3tarot.api.credit.CreditChargeOutcome;
import vn.t3tarot.api.credit.CreditChargeResult;
import vn.t3tarot.api.credit.PriceQuote;
import vn.t3tarot.api.credit.PricedSpread;
import vn.t3tarot.api.credit.shared.enumeration.CreditErrorCode;
import vn.t3tarot.api.reading.history.dto.response.ReadingCardResponse;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.ReadingKind;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.history.enumeration.TimeFrame;
import vn.t3tarot.api.reading.shared.entity.UserSettings;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;
import vn.t3tarot.api.reading.shared.repository.UserSettingsRepository;
import vn.t3tarot.api.reading.spread.dto.request.CreateSpreadReadingRequest;
import vn.t3tarot.api.reading.spread.entity.NewSpreadReading;
import vn.t3tarot.api.reading.spread.entity.SpreadCard;
import vn.t3tarot.api.reading.spread.entity.SpreadReadingResult;
import vn.t3tarot.api.reading.spread.entity.StoredSpreadCard;
import vn.t3tarot.api.reading.spread.entity.StoredSpreadReading;
import vn.t3tarot.api.reading.spread.repository.SpreadReadingHotPathRepository;

class CreateSpreadReadingTest {

    private static final UUID USER_A = UUID.fromString("3f2a9c1e-7b4d-4e8a-9c2f-1a2b3c4d5e6f");
    private static final UUID KEY_VALUE = UUID.fromString("8d3f2a64-5b1e-4c7a-9f0d-2e6b7c8d9a10");
    private static final IdempotencyKey KEY = new IdempotencyKey(KEY_VALUE);
    private static final Instant NOW = Instant.parse("2026-11-21T05:00:00Z");
    private static final ActiveContentView CONTENT = new ActiveContentView("rws", 7);
    private static final UserSettings BLOCKED_SETTINGS = new UserSettings(ReversalMode.BLOCKED, 7);
    private static final String PRICE_VERSION = "2026-12-v1";
    private static final PriceQuote THREE_CARD_QUOTE = new PriceQuote(20, PRICE_VERSION);
    private static final String QUESTION = "  Placeholder question text  ";
    private static final List<Integer> PICKED = List.of(4, 17, 60);
    private static final List<SpreadCard> DRAWN = List.of(
            new SpreadCard(0, CardPosition.PAST, 16, true, 4),
            new SpreadCard(1, CardPosition.PRESENT, 3, false, 17),
            new SpreadCard(2, CardPosition.FUTURE, 77, true, 60));
    private static final Map<Integer, CardView> CATALOG = Map.of(
            16, new CardView(16, "THE_TOWER"),
            3, new CardView(3, "THE_EMPRESS"),
            77, new CardView(77, "KING_OF_PENTACLES"));

    private final UserSettingsRepository userSettings = mock(UserSettingsRepository.class);
    private final SpreadReadingHotPathRepository readings = mock(SpreadReadingHotPathRepository.class);
    private final SpreadDrawer drawer = mock(SpreadDrawer.class);
    private final ContentApi contentApi = mock(ContentApi.class);
    private final CreditApi creditApi = mock(CreditApi.class);
    private final AuditApi auditApi = mock(AuditApi.class);
    private final VietnamClock clock = new VietnamClock(Clock.fixed(NOW, ZoneOffset.UTC));
    private final CreateSpreadReading createSpreadReading = new CreateSpreadReading(
            clock,
            new UuidV7Generator(clock, new SecureRandom()),
            userSettings,
            readings,
            drawer,
            contentApi,
            creditApi,
            auditApi);

    private static CreateSpreadReadingRequest request() {
        return request(QUESTION, PICKED);
    }

    private static CreateSpreadReadingRequest request(String question, List<Integer> picked) {
        return new CreateSpreadReadingRequest(
                SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH, question, 2, picked);
    }

    private static StoredSpreadReading stored(ReadingKind kind, List<Integer> pickedIndexes) {
        List<StoredSpreadCard> cards = List.of(
                new StoredSpreadCard(0, CardPosition.PAST, 16, true, pickedIndexes.get(0)),
                new StoredSpreadCard(1, CardPosition.PRESENT, 3, false, pickedIndexes.get(1)),
                new StoredSpreadCard(2, CardPosition.FUTURE, 77, true, pickedIndexes.get(2)));
        return new StoredSpreadReading(
                UUID.randomUUID(),
                kind,
                SpreadType.THREE_CARD,
                MeaningTopic.LOVE,
                TimeFrame.ONE_MONTH,
                ReadingStatus.DRAWN,
                2,
                20,
                PRICE_VERSION,
                cards);
    }

    private void givenReadyToCreate() {
        when(creditApi.quote(PricedSpread.THREE_CARD, 2)).thenReturn(THREE_CARD_QUOTE);
        when(userSettings.findActive(USER_A)).thenReturn(Optional.of(BLOCKED_SETTINGS));
        when(readings.findByKey(USER_A, KEY_VALUE)).thenReturn(Optional.empty());
        when(contentApi.findActiveContent()).thenReturn(Optional.of(CONTENT));
        when(drawer.draw(eq(ReversalMode.BLOCKED), eq(PICKED), any())).thenReturn(DRAWN);
        when(contentApi.findCards(any())).thenReturn(CATALOG);
        when(readings.insertIfAbsent(any())).thenReturn(Optional.of(UUID.randomUUID()));
        when(creditApi.charge(eq(USER_A), anyLong(), eq(KEY), any(), eq(PRICE_VERSION)))
                .thenReturn(new CreditChargeResult(CreditChargeOutcome.CHARGED, 25, 10));
    }

    private static void assertErrorCode(Throwable thrown, String code) {
        assertThat(thrown).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode().code())
                .isEqualTo(code));
    }

    @Nested
    class WhenCreatingANewReading {

        @Test
        void storesReadingCardsAndTrimmedQuestionThenChargesInThatOrder() {
            givenReadyToCreate();

            SpreadReadingResult result = createSpreadReading.execute(USER_A, KEY, request());

            ArgumentCaptor<NewSpreadReading> reading = ArgumentCaptor.forClass(NewSpreadReading.class);
            InOrder order = inOrder(readings, creditApi, auditApi);
            order.verify(readings).insertIfAbsent(reading.capture());
            order.verify(readings, times(3)).insertCard(eq(reading.getValue().id()), any(), eq("rws"), eq(NOW));
            order.verify(readings).insertQuestion(reading.getValue().id(), "Placeholder question text", NOW);
            order.verify(creditApi).charge(USER_A, 20, KEY, reading.getValue().id(), PRICE_VERSION);
            order.verify(auditApi).record(any());
            assertThat(result.isCreated()).isTrue();
            assertThat(reading.getValue().userId()).isEqualTo(USER_A);
            assertThat(reading.getValue().spreadType()).isEqualTo(SpreadType.THREE_CARD);
            assertThat(reading.getValue().topic()).isEqualTo(MeaningTopic.LOVE);
            assertThat(reading.getValue().timeFrame()).isEqualTo(TimeFrame.ONE_MONTH);
            assertThat(reading.getValue().reversalMode()).isEqualTo(ReversalMode.BLOCKED);
            assertThat(reading.getValue().deckId()).isEqualTo("rws");
            assertThat(reading.getValue().contentVersionId()).isEqualTo(7);
            assertThat(reading.getValue().idempotencyKey()).isEqualTo(KEY_VALUE);
            assertThat(reading.getValue().creditCost()).isEqualTo(20);
            assertThat(reading.getValue().priceVersion()).isEqualTo(PRICE_VERSION);
            assertThat(reading.getValue().questionLimit()).isEqualTo(2);
            assertThat(reading.getValue().drawnAt()).isEqualTo(NOW);
            assertThat(reading.getValue().questionExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
        }

        @Test
        void answersWithCardsPriceAndBalanceButNotTheQuestionOrTheDeck() {
            givenReadyToCreate();

            SpreadReadingResult result = createSpreadReading.execute(USER_A, KEY, request());

            assertThat(result.response().status()).isEqualTo(ReadingStatus.DRAWN);
            assertThat(result.response().creditCost()).isEqualTo(20);
            assertThat(result.response().balance()).isEqualTo(35);
            assertThat(result.response().questionLimit()).isEqualTo(2);
            assertThat(result.response().horizon()).isEqualTo(TimeFrame.ONE_MONTH);
            assertThat(result.response().cards())
                    .extracting(
                            ReadingCardResponse::position,
                            ReadingCardResponse::id,
                            ReadingCardResponse::code,
                            ReadingCardResponse::isReversed)
                    .containsExactly(
                            tuple(CardPosition.PAST, 16, "THE_TOWER", true),
                            tuple(CardPosition.PRESENT, 3, "THE_EMPRESS", false),
                            tuple(CardPosition.FUTURE, 77, "KING_OF_PENTACLES", true));
            assertThat(result.response().toString()).doesNotContain("Placeholder");
        }

        @Test
        void recordsAnAuditEntryWithoutTheQuestion() {
            givenReadyToCreate();

            SpreadReadingResult result = createSpreadReading.execute(USER_A, KEY, request());

            ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
            verify(auditApi).record(entry.capture());
            assertThat(entry.getValue().actorType()).isEqualTo(AuditActorType.USER);
            assertThat(entry.getValue().actorId()).isEqualTo(USER_A.toString());
            assertThat(entry.getValue().action()).isEqualTo("DRAW_CREATED");
            assertThat(entry.getValue().entityType()).isEqualTo("READING");
            assertThat(entry.getValue().entityId()).isEqualTo(result.response().readingId().toString());
            assertThat(entry.getValue().details()).isEqualTo(Map.of("kind", "SPREAD", "spreadType", "THREE_CARD"));
        }

        @Test
        void usesTheRetentionDaysOfTheUserForQuestionExpiry() {
            givenReadyToCreate();
            when(userSettings.findActive(USER_A)).thenReturn(Optional.of(new UserSettings(ReversalMode.BLOCKED, 30)));

            createSpreadReading.execute(USER_A, KEY, request());

            ArgumentCaptor<NewSpreadReading> reading = ArgumentCaptor.forClass(NewSpreadReading.class);
            verify(readings).insertIfAbsent(reading.capture());
            assertThat(reading.getValue().questionExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(30)));
        }
    }

    @Nested
    class WhenTheRequestCannotBeServed {

        @Test
        void rejectsAWrongPickedListBeforeTouchingAnything() {
            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request(QUESTION, List.of(1, 1, 2))))
                    .satisfies(ex -> assertErrorCode(ex, "error.spread.picked_invalid"));
            verifyNoInteractions(creditApi, userSettings, readings, drawer, contentApi, auditApi);
        }

        @Test
        void rejectsAQuestionLimitOutsideTheCreditRangeBeforeTouchingTheDatabase() {
            when(creditApi.quote(PricedSpread.THREE_CARD, 2))
                    .thenThrow(new ApiException(CreditErrorCode.QUESTION_LIMIT_OUT_OF_RANGE));

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.credit.question_limit_out_of_range"));
            verifyNoInteractions(userSettings, readings, drawer, contentApi, auditApi);
        }

        @Test
        void refusesAnAccountThatIsNotActive() {
            when(creditApi.quote(PricedSpread.THREE_CARD, 2)).thenReturn(THREE_CARD_QUOTE);
            when(userSettings.findActive(USER_A)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.auth.forbidden"));
            verifyNoInteractions(readings, drawer, contentApi, auditApi);
            verify(creditApi, never()).charge(any(), anyLong(), any(), any(), any());
        }

        @Test
        void refusesWithoutDrawingWhenNoContentIsActive() {
            givenReadyToCreate();
            when(contentApi.findActiveContent()).thenReturn(Optional.empty());

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.spread.content_unavailable"));
            verifyNoInteractions(drawer, auditApi);
            verify(readings, never()).insertIfAbsent(any());
            verify(creditApi, never()).charge(any(), anyLong(), any(), any(), any());
        }

        @Test
        void refusesBeforeWritingWhenTheReversalModeIsOpposite() {
            SpreadDrawer realDrawer = new SpreadDrawer(new SecureRandom());
            CreateSpreadReading withRealDrawer = new CreateSpreadReading(
                    clock,
                    new UuidV7Generator(clock, new SecureRandom()),
                    userSettings,
                    readings,
                    realDrawer,
                    contentApi,
                    creditApi,
                    auditApi);
            givenReadyToCreate();
            when(userSettings.findActive(USER_A)).thenReturn(Optional.of(new UserSettings(ReversalMode.OPPOSITE, 7)));

            assertThatThrownBy(() -> withRealDrawer.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.spread.reversal_mode_unsupported"));
            verify(readings, never()).insertIfAbsent(any());
            verify(creditApi, never()).charge(any(), anyLong(), any(), any(), any());
        }

        @Test
        void failsBeforeWritingWhenADrawnCardIsMissingFromTheCatalog() {
            givenReadyToCreate();
            when(contentApi.findCards(any())).thenReturn(Map.of(16, new CardView(16, "THE_TOWER")));

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.server.internal"));
            verify(readings, never()).insertIfAbsent(any());
            verify(creditApi, never()).charge(any(), anyLong(), any(), any(), any());
        }

        @Test
        void raisesPaymentRequiredWithoutAnAuditEntryWhenTheBalanceIsTooLow() {
            givenReadyToCreate();
            when(creditApi.charge(eq(USER_A), anyLong(), eq(KEY), any(), eq(PRICE_VERSION)))
                    .thenReturn(new CreditChargeResult(CreditChargeOutcome.INSUFFICIENT_BALANCE, 5, 0));

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.credit.insufficient_balance"));
            verifyNoInteractions(auditApi);
        }

        @Test
        void letsAConcurrentChargeConflictReachTheCaller() {
            givenReadyToCreate();
            when(creditApi.charge(eq(USER_A), anyLong(), eq(KEY), any(), eq(PRICE_VERSION)))
                    .thenThrow(new ApiException(CommonErrorCode.IDEMPOTENCY_KEY_IN_PROGRESS));

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.idempotency_key.in_progress"));
            verifyNoInteractions(auditApi);
        }
    }

    @Nested
    class WhenTheKeyWasAlreadyUsed {

        private void givenStored(StoredSpreadReading stored) {
            when(creditApi.quote(PricedSpread.THREE_CARD, 2)).thenReturn(THREE_CARD_QUOTE);
            when(userSettings.findActive(USER_A)).thenReturn(Optional.of(BLOCKED_SETTINGS));
            when(readings.findByKey(USER_A, KEY_VALUE)).thenReturn(Optional.of(stored));
            when(contentApi.findCards(any())).thenReturn(CATALOG);
        }

        @Test
        void returnsTheSameReadingWithoutDrawingWritingOrChargingAgain() {
            StoredSpreadReading stored = stored(ReadingKind.SPREAD, PICKED);
            givenStored(stored);
            when(creditApi.charge(USER_A, 20, KEY, stored.readingId(), PRICE_VERSION))
                    .thenReturn(new CreditChargeResult(CreditChargeOutcome.ALREADY_CHARGED, 20, 10));

            SpreadReadingResult result = createSpreadReading.execute(USER_A, KEY, request());

            assertThat(result.isCreated()).isFalse();
            assertThat(result.response().readingId()).isEqualTo(stored.readingId());
            assertThat(result.response().balance()).isEqualTo(30);
            assertThat(result.response().cards())
                    .extracting(ReadingCardResponse::code)
                    .containsExactly("THE_TOWER", "THE_EMPRESS", "KING_OF_PENTACLES");
            assertThat(result.response().cards())
                    .extracting(ReadingCardResponse::isReversed)
                    .containsExactly(true, false, true);
            verifyNoInteractions(drawer, auditApi);
            verify(readings, never()).insertIfAbsent(any());
            verify(readings, never()).insertCard(any(), any(), any(), any());
            verify(contentApi, never()).findActiveContent();
        }

        @Test
        void keepsTheStatusTheReadingHasReachedSince() {
            StoredSpreadReading stored = new StoredSpreadReading(
                    UUID.randomUUID(), ReadingKind.SPREAD, SpreadType.THREE_CARD, MeaningTopic.LOVE, TimeFrame.ONE_MONTH,
                    ReadingStatus.COMPLETED, 2, 20, PRICE_VERSION, stored(ReadingKind.SPREAD, PICKED).cards());
            givenStored(stored);
            when(creditApi.charge(USER_A, 20, KEY, stored.readingId(), PRICE_VERSION))
                    .thenReturn(new CreditChargeResult(CreditChargeOutcome.ALREADY_CHARGED, 20, 0));

            assertThat(createSpreadReading.execute(USER_A, KEY, request()).response().status())
                    .isEqualTo(ReadingStatus.COMPLETED);
        }

        @Test
        void rejectsTheSameKeyWithDifferentPickedIndexes() {
            givenStored(stored(ReadingKind.SPREAD, List.of(4, 17, 61)));

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.idempotency_key.is_reused"));
            verify(creditApi, never()).charge(any(), anyLong(), any(), any(), any());
        }

        @Test
        void rejectsTheSameKeyWithADifferentTopic() {
            givenStored(stored(ReadingKind.SPREAD, PICKED));
            CreateSpreadReadingRequest other = new CreateSpreadReadingRequest(
                    SpreadType.THREE_CARD, MeaningTopic.CAREER, TimeFrame.ONE_MONTH, QUESTION, 2, PICKED);

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, other))
                    .satisfies(ex -> assertErrorCode(ex, "error.idempotency_key.is_reused"));
        }

        @Test
        void rejectsAKeyThatBelongsToTheDailyCard() {
            givenStored(stored(ReadingKind.DAILY, PICKED));

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.idempotency_key.is_reused"));
            verify(creditApi, never()).charge(any(), anyLong(), any(), any(), any());
        }

        @Test
        void failsInsteadOfChargingWhenTheStoredReadingWasNeverCharged() {
            StoredSpreadReading stored = stored(ReadingKind.SPREAD, PICKED);
            givenStored(stored);
            when(creditApi.charge(USER_A, 20, KEY, stored.readingId(), PRICE_VERSION))
                    .thenReturn(new CreditChargeResult(CreditChargeOutcome.CHARGED, 0, 0));

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.server.internal"));
        }

        @Test
        void usesTheStoredPriceNotTheCurrentPriceWhenReplaying() {
            StoredSpreadReading stored = stored(ReadingKind.SPREAD, PICKED);
            givenStored(stored);
            when(creditApi.quote(PricedSpread.THREE_CARD, 2)).thenReturn(new PriceQuote(99, "2027-01-v2"));
            when(creditApi.charge(USER_A, 20, KEY, stored.readingId(), PRICE_VERSION))
                    .thenReturn(new CreditChargeResult(CreditChargeOutcome.ALREADY_CHARGED, 20, 10));

            SpreadReadingResult result = createSpreadReading.execute(USER_A, KEY, request());

            assertThat(result.response().creditCost()).isEqualTo(20);
        }
    }

    @Nested
    class WhenAnotherRequestWithTheSameKeyWinsTheRace {

        @Test
        void returnsTheWinnerWithoutWritingCardsOrChargingTheCreateWay() {
            StoredSpreadReading winner = stored(ReadingKind.SPREAD, PICKED);
            givenReadyToCreate();
            when(readings.findByKey(USER_A, KEY_VALUE)).thenReturn(Optional.empty(), Optional.of(winner));
            when(readings.insertIfAbsent(any())).thenReturn(Optional.empty());
            when(creditApi.charge(USER_A, 20, KEY, winner.readingId(), PRICE_VERSION))
                    .thenReturn(new CreditChargeResult(CreditChargeOutcome.ALREADY_CHARGED, 20, 10));

            SpreadReadingResult result = createSpreadReading.execute(USER_A, KEY, request());

            assertThat(result.isCreated()).isFalse();
            assertThat(result.response().readingId()).isEqualTo(winner.readingId());
            verify(readings, never()).insertCard(any(), any(), any(), any());
            verify(readings, never()).insertQuestion(any(), any(), any());
            verify(creditApi, times(1)).charge(any(), anyLong(), any(), any(), any());
            verifyNoInteractions(auditApi);
        }

        @Test
        void reportsKeyReuseWhenNoReadingOfTheCallerHoldsTheKey() {
            givenReadyToCreate();
            when(readings.findByKey(USER_A, KEY_VALUE)).thenReturn(Optional.empty());
            when(readings.insertIfAbsent(any())).thenReturn(Optional.empty());

            assertThatThrownBy(() -> createSpreadReading.execute(USER_A, KEY, request()))
                    .satisfies(ex -> assertErrorCode(ex, "error.idempotency_key.is_reused"));
            verify(creditApi, never()).charge(any(), anyLong(), any(), any(), any());
        }
    }
}
