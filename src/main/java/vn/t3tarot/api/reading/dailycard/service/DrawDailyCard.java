package vn.t3tarot.api.reading.dailycard.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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
import vn.t3tarot.api.content.CardOrientation;
import vn.t3tarot.api.content.ContentApi;
import vn.t3tarot.api.content.MeaningTopic;
import vn.t3tarot.api.reading.dailycard.dto.response.DailyCardResponse;
import vn.t3tarot.api.reading.dailycard.entity.DailyCardDraw;
import vn.t3tarot.api.reading.dailycard.entity.DailyReading;
import vn.t3tarot.api.reading.dailycard.entity.DrawnCard;
import vn.t3tarot.api.reading.dailycard.entity.NewDailyReading;
import vn.t3tarot.api.reading.shared.entity.UserSettings;
import vn.t3tarot.api.reading.dailycard.policy.DailyCardPolicy;
import vn.t3tarot.api.reading.dailycard.repository.ReadingHotPathRepository;
import vn.t3tarot.api.reading.shared.repository.UserSettingsRepository;
import vn.t3tarot.api.reading.shared.enumeration.ReadingErrorCode;
import vn.t3tarot.api.reading.shared.enumeration.ReadingStatus;

@Component
@RequiredArgsConstructor
@Transactional
class DrawDailyCard {

    private final VietnamClock clock;
    private final UuidV7Generator uuidGenerator;
    private final UserSettingsRepository userSettings;
    private final ReadingHotPathRepository readings;
    private final CardDrawer cardDrawer;
    private final ContentApi contentApi;
    private final AuditApi auditApi;

    DailyCardDraw execute(UUID userId, IdempotencyKey idempotencyKey) {
        ZonedDateTime now = clock.now();
        LocalDate drawDate = now.toLocalDate();
        UserSettings settings = userSettings.findActive(userId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.FORBIDDEN));
        Optional<DailyReading> existing = readings.findDaily(userId, drawDate);
        if (existing.isPresent()) {
            return toDraw(existing.get(), false);
        }
        ActiveContentView content = contentApi.findActiveContent()
                .orElseThrow(() -> new ApiException(ReadingErrorCode.DAILY_CARD_CONTENT_UNAVAILABLE));
        DrawnCard drawn = cardDrawer.draw(settings.reversalMode());
        requirePublishedMeaning(content, drawn);
        NewDailyReading newReading = new NewDailyReading(
                uuidGenerator.next(),
                userId,
                drawDate,
                settings.reversalMode(),
                content.deckId(),
                content.contentVersionId(),
                idempotencyKey.value(),
                now.toInstant(),
                expiryOf(now.toInstant(), settings));
        Optional<UUID> inserted = readings.insertDailyIfAbsent(newReading);
        if (inserted.isEmpty()) {
            DailyReading winner = readings.findDaily(userId, drawDate)
                    .orElseThrow(() -> new ApiException(CommonErrorCode.IDEMPOTENCY_KEY_REUSED));
            return toDraw(winner, false);
        }
        readings.insertDailyCard(newReading.id(), drawn, content.deckId(), newReading.drawnAt());
        recordAudit(userId, newReading.id());
        return toDraw(
                new DailyReading(newReading.id(), drawDate, ReadingStatus.DRAWN, drawn.cardId(), drawn.isReversed()),
                true);
    }

    private void requirePublishedMeaning(ActiveContentView content, DrawnCard drawn) {
        CardOrientation orientation = drawn.isReversed() ? CardOrientation.REVERSED : CardOrientation.UPRIGHT;
        if (!contentApi.hasPublishedMeaning(content.contentVersionId(), drawn.cardId(), orientation, MeaningTopic.GENERAL)) {
            throw new ApiException(ReadingErrorCode.DAILY_CARD_CONTENT_UNAVAILABLE);
        }
    }

    private static Instant expiryOf(Instant drawnAt, UserSettings settings) {
        return drawnAt.plus(settings.questionRetentionDays(), ChronoUnit.DAYS);
    }

    private void recordAudit(UUID userId, UUID readingId) {
        auditApi.record(new AuditEntry(
                AuditActorType.USER,
                userId.toString(),
                DailyCardPolicy.AUDIT_ACTION_DRAW_CREATED,
                DailyCardPolicy.AUDIT_ENTITY_TYPE,
                readingId.toString(),
                Map.of(DailyCardPolicy.AUDIT_DETAIL_KIND, DailyCardPolicy.AUDIT_KIND_DAILY)));
    }

    private DailyCardDraw toDraw(DailyReading reading, boolean isCreated) {
        String cardCode = contentApi.findCard(reading.cardId())
                .orElseThrow(this::inconsistentDailyReading)
                .code();
        return new DailyCardDraw(DailyCardResponse.from(reading, cardCode), isCreated);
    }

    private ApiException inconsistentDailyReading() {
        return new ApiException(CommonErrorCode.INTERNAL, "daily reading is missing after write");
    }
}
