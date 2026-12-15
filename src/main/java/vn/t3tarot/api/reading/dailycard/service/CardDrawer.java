package vn.t3tarot.api.reading.dailycard.service;

import java.security.SecureRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.reading.dailycard.entity.DrawnCard;
import vn.t3tarot.api.reading.dailycard.policy.DailyCardPolicy;
import vn.t3tarot.api.reading.shared.enumeration.ReadingErrorCode;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;

@Component
@RequiredArgsConstructor
class CardDrawer {

    private final SecureRandom secureRandom;

    DrawnCard draw(ReversalMode reversalMode) {
        boolean isReversed = switch (reversalMode) {
            case OFF -> false;
            case BLOCKED -> secureRandom.nextBoolean();
            case OPPOSITE -> throw new ApiException(ReadingErrorCode.DAILY_CARD_REVERSAL_MODE_UNSUPPORTED);
        };
        return new DrawnCard(secureRandom.nextInt(DailyCardPolicy.CARD_COUNT), isReversed);
    }
}
