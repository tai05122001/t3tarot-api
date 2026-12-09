package vn.t3tarot.api.reading.spread.policy;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.PricedSpread;
import vn.t3tarot.api.reading.history.enumeration.CardPosition;
import vn.t3tarot.api.reading.history.enumeration.SpreadType;
import vn.t3tarot.api.reading.shared.enumeration.ReadingErrorCode;

public final class SpreadPolicy {

    public static final int DECK_SIZE = 78;
    public static final int MAX_PICKED_INDEX = DECK_SIZE - 1;
    public static final int MAX_CARDS = 7;
    public static final int QUESTION_MAX_LENGTH = 500;
    public static final String AUDIT_ACTION_DRAW_CREATED = "DRAW_CREATED";
    public static final String AUDIT_ENTITY_TYPE = "READING";
    public static final String AUDIT_DETAIL_KIND = "kind";
    public static final String AUDIT_DETAIL_SPREAD_TYPE = "spreadType";
    public static final String AUDIT_KIND_SPREAD = "SPREAD";

    private static final Map<SpreadType, List<CardPosition>> LAYOUTS = Map.of(
            SpreadType.ONE_CARD, List.of(CardPosition.POSITION_1),
            SpreadType.THREE_CARD, List.of(CardPosition.PAST, CardPosition.PRESENT, CardPosition.FUTURE),
            SpreadType.FIVE_CARD,
                    List.of(
                            CardPosition.PAST,
                            CardPosition.PRESENT,
                            CardPosition.NEAR_FUTURE,
                            CardPosition.ADVICE,
                            CardPosition.OUTCOME),
            SpreadType.SEVEN_CARD,
                    List.of(
                            CardPosition.POSITION_1,
                            CardPosition.POSITION_2,
                            CardPosition.POSITION_3,
                            CardPosition.POSITION_4,
                            CardPosition.POSITION_5,
                            CardPosition.POSITION_6,
                            CardPosition.POSITION_7));

    private SpreadPolicy() {
    }

    public static List<CardPosition> positionsOf(SpreadType spreadType) {
        return LAYOUTS.get(spreadType);
    }

    public static PricedSpread pricedSpreadOf(SpreadType spreadType) {
        return PricedSpread.valueOf(spreadType.name());
    }

    public static void requirePicked(List<Integer> picked, int cardCount) {
        if (picked == null || picked.size() != cardCount) {
            throw new ApiException(ReadingErrorCode.SPREAD_PICKED_INVALID);
        }
        Set<Integer> seen = new HashSet<>();
        for (Integer index : picked) {
            if (index == null || index < 0 || index > MAX_PICKED_INDEX || !seen.add(index)) {
                throw new ApiException(ReadingErrorCode.SPREAD_PICKED_INVALID);
            }
        }
    }
}
