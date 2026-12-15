package vn.t3tarot.api.content.kbadmin.policy;

public final class KbAdminPolicy {

    public static final String AUDIT_ENTITY_CARD_MEANING = "CARD_MEANING";
    public static final String AUDIT_ENTITY_CONTENT_VERSION = "CONTENT_VERSION";
    public static final String AUDIT_ACTION_VERSION_ACTIVATED = "KB_VERSION_ACTIVATED";
    public static final String AUDIT_DETAIL_VERSION_ID = "versionId";
    public static final String AUDIT_DETAIL_CARD_ID = "cardId";
    public static final String AUDIT_DETAIL_ORIENTATION = "orientation";
    public static final String AUDIT_DETAIL_TOPIC = "topic";
    public static final String AUDIT_DETAIL_FROM_STATUS = "fromStatus";
    public static final String AUDIT_DETAIL_TO_STATUS = "toStatus";
    public static final String AUDIT_DETAIL_BULK = "bulk";
    public static final String AUDIT_DETAIL_IDEMPOTENCY_KEY = "idempotencyKey";
    public static final String AUDIT_DETAIL_PREVIOUS_ACTIVE_ID = "previousActiveId";
    public static final String AUDIT_DETAIL_REQUIRED_TOPICS = "requiredTopics";
    public static final String AUDIT_DETAIL_SEGMENT_COUNT = "segmentCount";
    public static final int ORIENTATIONS_PER_CARD = 2;
    public static final int REVIEW_NOTE_MAX_LENGTH = 1000;
    public static final int VERSION_LIST_LIMIT = 100;
    public static final int BULK_IDS_HARD_LIMIT = 1000;

    private KbAdminPolicy() {
    }
}
