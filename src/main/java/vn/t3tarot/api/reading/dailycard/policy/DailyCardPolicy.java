package vn.t3tarot.api.reading.dailycard.policy;

public final class DailyCardPolicy {

    public static final int CARD_COUNT = 78;
    public static final String AUDIT_ACTION_DRAW_CREATED = "DRAW_CREATED";
    public static final String AUDIT_ENTITY_TYPE = "READING";
    public static final String AUDIT_DETAIL_KIND = "kind";
    public static final String AUDIT_KIND_DAILY = "DAILY";

    private DailyCardPolicy() {
    }
}
