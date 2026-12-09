package vn.t3tarot.api.interpretation.providerconfig.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.interpretation.providerconfig.entity.LlmProviderChange;
import vn.t3tarot.api.interpretation.providerconfig.entity.LlmProviderConfig;

@Repository
@RequiredArgsConstructor
public class LlmProviderConfigHotPathRepository {

    private static final String COLUMNS = "code, enabled, model, timeout_ms, max_output_tokens, priority,"
            + " api_key_env, revision, last_idempotency_key, updated_by, updated_at";

    private static final String SELECT_ALL = "SELECT " + COLUMNS + " FROM llm_provider_config ORDER BY priority, code";

    private static final String SELECT_ENABLED =
            "SELECT " + COLUMNS + " FROM llm_provider_config WHERE enabled ORDER BY priority, code";

    private static final String SELECT_ONE = "SELECT " + COLUMNS + " FROM llm_provider_config WHERE code = :code";

    private static final String UPDATE_IF_REVISION_MATCHES = """
            UPDATE llm_provider_config
            SET enabled = :enabled, model = :model, timeout_ms = :timeoutMs, max_output_tokens = :maxOutputTokens,
                priority = :priority, api_key_env = :apiKeyEnv, revision = revision + 1,
                last_idempotency_key = :idempotencyKey, updated_by = :updatedBy, updated_at = :updatedAt
            WHERE code = :code AND revision = :expectedRevision
            """ + "RETURNING " + COLUMNS;

    private final JdbcClient jdbcClient;

    public List<LlmProviderConfig> findAll() {
        return jdbcClient.sql(SELECT_ALL).query(LlmProviderConfigHotPathRepository::map).list();
    }

    public List<LlmProviderConfig> findEnabled() {
        return jdbcClient.sql(SELECT_ENABLED).query(LlmProviderConfigHotPathRepository::map).list();
    }

    public Optional<LlmProviderConfig> find(String code) {
        return jdbcClient.sql(SELECT_ONE)
                .param("code", code)
                .query(LlmProviderConfigHotPathRepository::map)
                .optional();
    }

    public Optional<LlmProviderConfig> updateIfRevisionMatches(
            String code, LlmProviderChange change, UUID idempotencyKey, UUID updatedBy, Instant updatedAt) {
        return jdbcClient.sql(UPDATE_IF_REVISION_MATCHES)
                .param("code", code)
                .param("enabled", change.enabled())
                .param("model", change.model())
                .param("timeoutMs", change.timeoutMs())
                .param("maxOutputTokens", change.maxOutputTokens())
                .param("priority", change.priority())
                .param("apiKeyEnv", change.apiKeyEnv())
                .param("expectedRevision", change.expectedRevision())
                .param("idempotencyKey", idempotencyKey)
                .param("updatedBy", updatedBy)
                .param("updatedAt", OffsetDateTime.ofInstant(updatedAt, ZoneOffset.UTC))
                .query(LlmProviderConfigHotPathRepository::map)
                .optional();
    }

    private static LlmProviderConfig map(ResultSet rs, int rowNum) throws SQLException {
        return new LlmProviderConfig(
                rs.getString("code"),
                rs.getBoolean("enabled"),
                rs.getString("model"),
                rs.getInt("timeout_ms"),
                rs.getInt("max_output_tokens"),
                rs.getInt("priority"),
                rs.getString("api_key_env"),
                rs.getInt("revision"),
                rs.getObject("last_idempotency_key", UUID.class),
                rs.getObject("updated_by", UUID.class),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}
