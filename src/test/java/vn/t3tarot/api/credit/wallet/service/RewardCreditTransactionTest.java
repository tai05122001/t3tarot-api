package vn.t3tarot.api.credit.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.t3tarot.api.common.idempotency.IdempotencyKey;
import vn.t3tarot.api.credit.CreditRewardOutcome;
import vn.t3tarot.api.credit.CreditRewardResult;
import vn.t3tarot.api.credit.RewardCap;
import vn.t3tarot.api.credit.RewardIntegrationTest;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;

class RewardCreditTransactionTest extends RewardIntegrationTest {

    private static final String SOURCE = "daily:flip:2026-11-08";

    @Autowired
    private WalletFacade credit;

    @Autowired
    private CreditWalletHotPathRepository wallets;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private UUID userId;

    @BeforeEach
    void registerOnDayOneWithAWalletAndFreezeOnDayEight() {
        userId = createUserRegisteredAt(REGISTERED_ON_DAY_1);
        wallets.createIfAbsent(userId, rulesOn(day(1)));
        recordActivity(userId, day(7));
        clock.freezeAt(noonOf(day(8)));
    }

    private CreditRewardResult rewardInRolledBackTransaction(long amount, RewardCap cap) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        return template.execute(status -> {
            CreditRewardResult result = credit.reward(
                    userId, amount, SOURCE, new IdempotencyKey(UUID.randomUUID()), cap);
            status.setRollbackOnly();
            return result;
        });
    }

    @Test
    void rollingBackAfterARewardUndoesTheRewardTheTallyAndTheSettlement() {
        CreditRewardResult result = rewardInRolledBackTransaction(2, RewardCap.of(day(8), CAP));

        assertThat(result.outcome()).isEqualTo(CreditRewardOutcome.REWARDED);
        assertThat(countRewards(userId)).isZero();
        assertThat(tallyOf(userId, day(8))).isEmpty();
        assertThat(cycleNoOf(userId)).isEqualTo(1);
        assertThat(freeBalanceOf(userId)).isEqualTo(GRANT);
        assertThat(ledgerOf(userId)).hasSize(1);
    }

    @Test
    void rollingBackAfterTheCapIsReachedLeavesNoSettlementRowEither() {
        CreditRewardResult result = rewardInRolledBackTransaction(CAP + 1, RewardCap.of(day(8), CAP));

        assertThat(result.outcome()).isEqualTo(CreditRewardOutcome.CAP_REACHED);
        assertThat(countRewards(userId)).isZero();
        assertThat(tallyOf(userId, day(8))).isEmpty();
        assertThat(cycleNoOf(userId)).isEqualTo(1);
        assertThat(countLedger(userId, "EXPIRE")).isZero();
        assertThat(ledgerOf(userId)).hasSize(1);
    }

    @Test
    void committingARewardMakesTheRewardTheTallyAndTheSettlementVisibleTogether() {
        CreditRewardResult result = credit.reward(
                userId, 2, SOURCE, new IdempotencyKey(UUID.randomUUID()), RewardCap.of(day(8), CAP));

        assertThat(result.outcome()).isEqualTo(CreditRewardOutcome.REWARDED);
        assertThat(result.rewardedAmount()).isEqualTo(2);
        assertThat(result.balanceAfter()).isEqualTo(GRANT + 2);
        assertThat(result.replayed()).isFalse();
        assertThat(tallyOf(userId, day(8))).contains(2L);
        assertThat(cycleNoOf(userId)).isEqualTo(2);
        assertThat(ledgerTotal(userId)).isEqualTo(balanceOf(userId));
    }
}
