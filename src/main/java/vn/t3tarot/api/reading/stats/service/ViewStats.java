package vn.t3tarot.api.reading.stats.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.common.time.VietnamClock;
import vn.t3tarot.api.reading.stats.dto.response.StatsResponse;
import vn.t3tarot.api.reading.stats.dto.response.TopCardResponse;
import vn.t3tarot.api.reading.stats.dto.response.TopicShareResponse;
import vn.t3tarot.api.reading.stats.entity.ReadingTotals;
import vn.t3tarot.api.reading.stats.entity.TopCard;
import vn.t3tarot.api.reading.stats.policy.StatsPolicy;
import vn.t3tarot.api.reading.stats.repository.StatsRepository;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class ViewStats {

    private final VietnamClock clock;
    private final StatsRepository stats;

    StatsResponse execute(UUID userId) {
        LocalDate registeredDate = stats.findActiveMemberSince(userId)
                .map(memberSince -> memberSince.atZone(VietnamClock.ZONE).toLocalDate())
                .orElseThrow(() -> new ApiException(CommonErrorCode.FORBIDDEN));
        LocalDate today = clock.today();
        ReadingTotals totals = stats.findTotals(userId);
        List<TopicShareResponse> topics = TopicShareCalculator.calculate(stats.countSpreadsByTopic(userId));
        List<TopCardResponse> topCards = stats.findTopCards(userId, StatsPolicy.TOP_CARD_LIMIT).stream()
                .map(ViewStats::toResponse)
                .toList();
        return new StatsResponse(
                totals.readingCount(),
                stats.countDailyStreak(userId, today),
                totals.followupCount(),
                Math.max(0, ChronoUnit.DAYS.between(registeredDate, today)),
                topics,
                topCards);
    }

    private static TopCardResponse toResponse(TopCard topCard) {
        return new TopCardResponse(topCard.cardCode(), topCard.count());
    }
}
