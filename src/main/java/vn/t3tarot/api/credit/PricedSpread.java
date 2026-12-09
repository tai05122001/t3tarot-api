package vn.t3tarot.api.credit;

public enum PricedSpread {
    ONE_CARD(1),
    THREE_CARD(3),
    FIVE_CARD(5),
    SEVEN_CARD(7);

    private final int cardCount;

    PricedSpread(int cardCount) {
        this.cardCount = cardCount;
    }

    public int cardCount() {
        return cardCount;
    }
}
