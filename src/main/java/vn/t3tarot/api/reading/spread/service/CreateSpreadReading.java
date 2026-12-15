package vn.t3tarot.api.reading.spread.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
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
import vn.t3tarot.api.credit.CreditApi;
import vn.t3tarot.api.credit.CreditChargeOutcome;
import vn.t3tarot.api.credit.CreditChargeResult;
import vn.t3tarot.api.credit.PriceQuote;
import vn.t3tarot.api.reading.history.dto.response.ReadingCardResponse;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.shared.entity.UserSettings;
import vn.t3tarot.api.reading.shared.enumeration.ReadingErrorCode;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;
import vn.t3tarot.api.reading.shared.repository.UserSettingsRepository;
import vn.t3tarot.api.reading.spread.dto.request.CreateSpreadReadingRequest;
import vn.t3tarot.api.reading.spread.dto.response.SpreadReadingResponse;
import vn.t3tarot.api.reading.spread.entity.NewSpreadReading;
import vn.t3tarot.api.reading.spread.entity.SpreadCard;
import vn.t3tarot.api.reading.spread.entity.SpreadReadingResult;
import vn.t3tarot.api.reading.spread.entity.StoredSpreadCard;
import vn.t3tarot.api.reading.spread.entity.StoredSpreadReading;
import vn.t3tarot.api.reading.spread.policy.SpreadPolicy;
import vn.t3tarot.api.reading.spread.repository.SpreadReadingHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional
class CreateSpreadReading {

    private final VietnamClock clock;
    private final UuidV7Generator uuidGenerator;
    private final UserSettingsRepository userSettings;
    private final SpreadReadingHotPathRepository readings;
    private final SpreadDrawer drawer;
    private final ContentApi contentApi;
    private final CreditApi creditApi;
    private final AuditApi auditApi;

    SpreadReadingResult execute(UUID userId, IdempotencyKey idempotencyKey, CreateSpreadReadingRequest request) {
        List<CardPosition> positions = SpreadPolicy.positionsOf(request.spreadType());
        SpreadPolicy.requirePicked(request.picked(), positions.size());
        PriceQuote quote = creditApi.quote(SpreadPolicy.pricedSpreadOf(request.spreadType()), request.questionLimit());
        UserSettings settings = userSettings.findActive(userId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.FORBIDDEN));
        Optional<StoredSpreadReading> existing = readings.findByKey(userId, idempotencyKey.value());
        if (existing.isPresent()) {
            return replay(userId, idempotencyKey, existing.get(), request);
        }
        ActiveContentView content = contentApi.findActiveContent()
                .orElseThrow(() -> new ApiException(ReadingErrorCode.SPREAD_CONTENT_UNAVAILABLE));
        List<SpreadCard> cards = drawer.draw(settings.reversalMode(), request.picked(), positions);
        Map<Integer, CardView> catalog = contentApi.findCards(cardIdsOf(cards));
        List<ReadingCardResponse> cardResponses = cards.stream()
                .map(card -> toCardResponse(card.position(), card.cardId(), card.isReversed(), catalog))
                .toList();
        Instant drawnAt = clock.instant();
        NewSpreadReading newReading = new NewSpreadReading(
                uuidGenerator.next(),
                userId,
                request.spreadType(),
                request.topic(),
                request.horizon(),
                settings.reversalMode(),
                content.deckId(),
                content.contentVersionId(),
                idempotencyKey.value(),
                drawnAt,
                drawnAt.plus(settings.questionRetentionDays(), ChronoUnit.DAYS),
                quote.cost(),
                quote.priceVersion(),
                request.questionLimit());
        Optional<UUID> inserted = readings.insertIfAbsent(newReading);
        if (inserted.isEmpty()) {
            StoredSpreadReading winner = readings.findByKey(userId, idempotencyKey.value())
                    .orElseThrow(() -> new ApiException(CommonErrorCode.IDEMPOTENCY_KEY_REUSED));
            return replay(userId, idempotencyKey, winner, request);
        }
        UUID readingId = newReading.id();
        cards.forEach(card -> readings.insertCard(readingId, card, content.deckId(), drawnAt));
        readings.insertQuestion(readingId, request.question().strip(), drawnAt);
        CreditChargeResult charge = creditApi
                .charge(userId, quote.cost(), idempotencyKey, readingId, quote.priceVersion())
                .requireCharged();
        recordAudit(userId, readingId, request);
        SpreadReadingResponse response = new SpreadReadingResponse(
                readingId,
                ReadingStatus.DRAWN,
                request.spreadType(),
                request.topic(),
                request.horizon(),
                request.questionLimit(),
                quote.cost(),
                charge.totalBalance(),
                cardResponses);
        return new SpreadReadingResult(response, true);
    }

    private SpreadReadingResult replay(
            UUID userId, IdempotencyKey idempotencyKey, StoredSpreadReading stored, CreateSpreadReadingRequest request) {
        if (!stored.matches(
                request.spreadType(), request.topic(), request.horizon(), request.questionLimit(), request.picked())) {
            throw new ApiException(CommonErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        CreditChargeResult charge = creditApi.charge(
                userId, stored.creditCost(), idempotencyKey, stored.readingId(), stored.priceVersion());
        if (charge.outcome() != CreditChargeOutcome.ALREADY_CHARGED) {
            throw new ApiException(CommonErrorCode.INTERNAL, "replayed spread reading has no recorded charge");
        }
        Map<Integer, CardView> catalog = contentApi.findCards(
                stored.cards().stream().map(StoredSpreadCard::cardId).collect(Collectors.toSet()));
        List<ReadingCardResponse> cardResponses = stored.cards().stream()
                .map(card -> toCardResponse(card.position(), card.cardId(), card.isReversed(), catalog))
                .toList();
        SpreadReadingResponse response = new SpreadReadingResponse(
                stored.readingId(),
                stored.status(),
                stored.spreadType(),
                stored.topic(),
                stored.timeFrame(),
                stored.questionLimit(),
                stored.creditCost(),
                charge.totalBalance(),
                cardResponses);
        return new SpreadReadingResult(response, false);
    }

    private static Set<Integer> cardIdsOf(List<SpreadCard> cards) {
        return cards.stream().map(SpreadCard::cardId).collect(Collectors.toSet());
    }

    private static ReadingCardResponse toCardResponse(
            CardPosition position, int cardId, boolean isReversed, Map<Integer, CardView> catalog) {
        CardView view = catalog.get(cardId);
        if (view == null) {
            throw new ApiException(CommonErrorCode.INTERNAL, "drawn card is missing from the card catalog");
        }
        return new ReadingCardResponse(position, cardId, view.code(), isReversed);
    }

    private void recordAudit(UUID userId, UUID readingId, CreateSpreadReadingRequest request) {
        auditApi.record(new AuditEntry(
                AuditActorType.USER,
                userId.toString(),
                SpreadPolicy.AUDIT_ACTION_DRAW_CREATED,
                SpreadPolicy.AUDIT_ENTITY_TYPE,
                readingId.toString(),
                Map.of(
                        SpreadPolicy.AUDIT_DETAIL_KIND, SpreadPolicy.AUDIT_KIND_SPREAD,
                        SpreadPolicy.AUDIT_DETAIL_SPREAD_TYPE, request.spreadType().name())));
    }
}
