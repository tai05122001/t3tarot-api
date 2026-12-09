package vn.t3tarot.api.reading.spread.service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.shared.enumeration.ReadingErrorCode;
import vn.t3tarot.api.reading.shared.enumeration.ReversalMode;
import vn.t3tarot.api.reading.spread.entity.SpreadCard;
import vn.t3tarot.api.reading.spread.policy.SpreadPolicy;

@Component
@RequiredArgsConstructor
class SpreadDrawer {

    private final SecureRandom secureRandom;

    List<SpreadCard> draw(ReversalMode reversalMode, List<Integer> picked, List<CardPosition> positions) {
        if (reversalMode == ReversalMode.OPPOSITE) {
            throw new ApiException(ReadingErrorCode.SPREAD_REVERSAL_MODE_UNSUPPORTED);
        }
        int[] deck = shuffledDeck();
        List<SpreadCard> cards = new ArrayList<>(positions.size());
        for (int index = 0; index < positions.size(); index++) {
            int pickedIndex = picked.get(index);
            boolean isReversed = reversalMode == ReversalMode.BLOCKED && secureRandom.nextBoolean();
            cards.add(new SpreadCard(index, positions.get(index), deck[pickedIndex], isReversed, pickedIndex));
        }
        return List.copyOf(cards);
    }

    private int[] shuffledDeck() {
        int[] deck = new int[SpreadPolicy.DECK_SIZE];
        for (int index = 0; index < deck.length; index++) {
            deck[index] = index;
        }
        for (int index = deck.length - 1; index > 0; index--) {
            int swapWith = secureRandom.nextInt(index + 1);
            int held = deck[index];
            deck[index] = deck[swapWith];
            deck[swapWith] = held;
        }
        return deck;
    }
}
