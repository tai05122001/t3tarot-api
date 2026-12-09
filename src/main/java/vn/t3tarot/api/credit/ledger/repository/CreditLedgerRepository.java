package vn.t3tarot.api.credit.ledger.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.t3tarot.api.credit.ledger.entity.LedgerEntry;
import vn.t3tarot.api.credit.shared.enumeration.LedgerEntryType;

@Repository
@RequiredArgsConstructor
public class CreditLedgerRepository {

    private static final String EXISTS_ACTIVE_USER = """
            SELECT EXISTS (SELECT 1 FROM app_user WHERE id = :userId AND status = 'ACTIVE')
            """;

    private static final String COUNT_BY_USER = "SELECT count(*) FROM credit_ledger WHERE user_id = :userId";

    private static final String SELECT_PAGE = """
            SELECT id, entry_type, amount, free_delta, paid_delta, balance_after, cycle_no, reading_id,
                   followup_id, price_version, occurred_at
            FROM credit_ledger
            WHERE user_id = :userId
            ORDER BY id DESC
            LIMIT :limit OFFSET :offset
            """;

    private final JdbcClient jdbcClient;

    public boolean isActiveUser(UUID userId) {
        return Boolean.TRUE.equals(jdbcClient.sql(EXISTS_ACTIVE_USER)
                .param("userId", userId)
                .query(Boolean.class)
                .single());
    }

    public long countByUser(UUID userId) {
        return jdbcClient.sql(COUNT_BY_USER)
                .param("userId", userId)
                .query(Long.class)
                .single();
    }

    public List<LedgerEntry> findPage(UUID userId, int limit, long offset) {
        return jdbcClient.sql(SELECT_PAGE)
                .param("userId", userId)
                .param("limit", limit)
                .param("offset", offset)
                .query((rs, rowNum) -> new LedgerEntry(
                        rs.getLong("id"),
                        LedgerEntryType.valueOf(rs.getString("entry_type")),
                        rs.getLong("amount"),
                        rs.getLong("free_delta"),
                        rs.getLong("paid_delta"),
                        rs.getLong("balance_after"),
                        rs.getInt("cycle_no"),
                        rs.getObject("reading_id", UUID.class),
                        rs.getObject("followup_id", UUID.class),
                        rs.getString("price_version"),
                        rs.getObject("occurred_at", OffsetDateTime.class).toInstant()))
                .list();
    }
}
