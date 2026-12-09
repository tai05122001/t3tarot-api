package vn.t3tarot.api.interpretation.providerconfig.policy;

public final class ProviderConfigPolicy {

    public static final String API_KEY_ENV_REGEX = "^LLM_[A-Z0-9_]+_API_KEY$";
    public static final int MAX_API_KEY_ENV_LENGTH = 64;
    public static final String MODEL_REGEX = "^[A-Za-z0-9][A-Za-z0-9._:/-]*$";
    public static final int MAX_MODEL_LENGTH = 64;
    public static final int MIN_PRIORITY = 1;
    public static final int MAX_PRIORITY = 100;
    public static final int MIN_REVISION = 1;
    public static final String AUDIT_ACTION_UPDATED = "LLM_PROVIDER_UPDATED";
    public static final String AUDIT_ENTITY_TYPE = "LLM_PROVIDER";
    public static final String AUDIT_DETAIL_REVISION = "revision";

    private ProviderConfigPolicy() {
    }
}
