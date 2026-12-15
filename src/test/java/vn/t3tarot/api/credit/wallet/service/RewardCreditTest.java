package vn.t3tarot.api.credit.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.KEY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.LAST_MILLI_OF_DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.USER_A;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.rulesFactoryAt;

import java.util.Optional;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.CreditRewardOutcome;
import vn.t3tarot.api.credit.CreditRewardResult;
import vn.t3tarot.api.credit.RewardCap;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.entity.WalletReward;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;

class RewardCreditTest {

    private static final String SOURCE = "daily:flip:2026-11-21";
    private static final RewardCap CAP = RewardCap.of(DAY, 5);

    private final CreditWalletHotPathRepository wallets = mock(CreditWalletHotPathRepository.class);
    private final RewardCredit rewardCredit =
            new RewardCredit(rulesFactoryAt(LAST_MILLI_OF_DAY), new WalletCreation(wallets), wallets);

    private Optional<WalletReward> rewardOf2() {
        return wallets.reward(
                eq(USER_A), eq(2L), eq(SOURCE), eq(KEY.value()), eq(CAP), any(SettlementRules.class));
    }

    private void stubReward(Optional<WalletReward> result) {
        when(rewardOf2()).thenReturn(result);
    }

    private static Optional<WalletReward> walletReward(WalletOperationStatus status, long amount, long balance) {
        return Optional.of(new WalletReward(status, amount, balance));
    }

    private CreditRewardResult rewardOf2Tokens() {
        return rewardCredit.execute(USER_A, 2, SOURCE, KEY, CAP);
    }

    @Nested
    class MappingTheWalletAnswer {

        @Test
        void reportsRewardedWithTheAmountAndTheBalanceAfter() {
            stubReward(walletReward(WalletOperationStatus.REWARDED, 2, 52));

            CreditRewardResult result = rewardOf2Tokens();

            assertThat(result).isEqualTo(new CreditRewardResult(CreditRewardOutcome.REWARDED, 2, 52, false));
            assertThat(result.isRewarded()).isTrue();
        }

        @Test
        void reportsAReplayAsRewardedWithTheReplayFlag() {
            stubReward(walletReward(WalletOperationStatus.ALREADY_REWARDED, 2, 52));

            CreditRewardResult result = rewardOf2Tokens();

            assertThat(result).isEqualTo(new CreditRewardResult(CreditRewardOutcome.REWARDED, 2, 52, true));
            assertThat(result.isRewarded()).isTrue();
        }

        @Test
        void reportsAnAlreadyClaimedSourceWithoutAnAmount() {
            stubReward(walletReward(WalletOperationStatus.ALREADY_CLAIMED, 0, 52));

            CreditRewardResult result = rewardOf2Tokens();

            assertThat(result).isEqualTo(new CreditRewardResult(CreditRewardOutcome.ALREADY_CLAIMED, 0, 52, false));
            assertThat(result.isRewarded()).isFalse();
        }

        @Test
        void reportsTheDailyCapAsReachedWithoutThrowing() {
            stubReward(walletReward(WalletOperationStatus.CAP_REACHED, 0, 50));

            CreditRewardResult result = rewardOf2Tokens();

            assertThat(result.outcome()).isEqualTo(CreditRewardOutcome.CAP_REACHED);
            assertThat(result.isRewarded()).isFalse();
        }

        @Test
        void reportsAKeyReusedForAnotherSource() {
            stubReward(walletReward(WalletOperationStatus.IDEMPOTENCY_KEY_REUSED, 0, 50));

            assertThat(rewardOf2Tokens().outcome()).isEqualTo(CreditRewardOutcome.IDEMPOTENCY_KEY_REUSED);
        }

        @Test
        void refusesAStatusThatIsNotARewardStatus() {
            stubReward(walletReward(WalletOperationStatus.CHARGED, 0, 50));

            assertThatThrownBy(() -> rewardOf2Tokens()).isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    class WhenTheWalletDoesNotExistYet {

        @Test
        void createsItAndRewardsAgain() {
            when(rewardOf2())
                    .thenReturn(Optional.empty())
                    .thenReturn(walletReward(WalletOperationStatus.REWARDED, 2, 52));

            CreditRewardResult result = rewardOf2Tokens();

            assertThat(result.outcome()).isEqualTo(CreditRewardOutcome.REWARDED);
            verify(wallets).createIfAbsent(eq(USER_A), any(SettlementRules.class));
        }

        @Test
        void answersForbiddenWhenTheAccountCannotOwnAWallet() {
            stubReward(Optional.empty());

            assertThatThrownBy(() -> rewardOf2Tokens())
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                            .isEqualTo(CommonErrorCode.FORBIDDEN));
        }
    }

    @Nested
    class WhenTwoRequestsRaceOnTheSameKeyOrSource {

        @Test
        void answersIdempotencyKeyInProgressWhenTheLedgerRejectsTheSecondReward() {
            when(rewardOf2()).thenThrow(new DuplicateKeyException("ux_credit_ledger_reward_source"));

            assertThatThrownBy(() -> rewardOf2Tokens())
                    .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                            .isEqualTo(CommonErrorCode.IDEMPOTENCY_KEY_IN_PROGRESS));
        }
    }

    @Nested
    class WhenTheArgumentsAreInvalid {

        @Test
        void rejectsAnAmountBelowOneToken() {
            assertThatThrownBy(() -> rewardCredit.execute(USER_A, 0, SOURCE, KEY, CAP))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> rewardCredit.execute(USER_A, -3, SOURCE, KEY, CAP))
                    .isInstanceOf(IllegalArgumentException.class);
            verify(wallets, never()).reward(any(), anyLong(), any(), any(), any(), any());
        }

        @Test
        void rejectsABlankOrTooLongSourceRef() {
            assertThatThrownBy(() -> rewardCredit.execute(USER_A, 2, " ", KEY, CAP))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> rewardCredit.execute(USER_A, 2, "s".repeat(65), KEY, CAP))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void acceptsASourceRefOfExactlyTheMaximumLength() {
            String longest = "s".repeat(64);
            when(wallets.reward(
                            eq(USER_A), eq(2L), eq(longest), eq(KEY.value()), eq(CAP), any(SettlementRules.class)))
                    .thenReturn(walletReward(WalletOperationStatus.REWARDED, 2, 52));

            assertThat(rewardCredit.execute(USER_A, 2, longest, KEY, CAP).isRewarded()).isTrue();
        }

        @Test
        void rejectsMissingArguments() {
            assertThatThrownBy(() -> rewardCredit.execute(null, 2, SOURCE, KEY, CAP))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> rewardCredit.execute(USER_A, 2, null, KEY, CAP))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> rewardCredit.execute(USER_A, 2, SOURCE, null, CAP))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> rewardCredit.execute(USER_A, 2, SOURCE, KEY, null))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}
