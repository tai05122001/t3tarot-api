package vn.t3tarot.api.credit.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.KEY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.READING_OF_USER_A;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.USER_A;

import org.junit.jupiter.api.Test;
import vn.t3tarot.api.credit.CreditChargeOutcome;
import vn.t3tarot.api.credit.CreditChargeResult;
import vn.t3tarot.api.credit.CreditRefundOutcome;
import vn.t3tarot.api.credit.CreditRefundResult;
import vn.t3tarot.api.credit.CreditRewardOutcome;
import vn.t3tarot.api.credit.CreditRewardResult;
import vn.t3tarot.api.credit.CreditTestProperties;
import vn.t3tarot.api.credit.PriceQuote;
import vn.t3tarot.api.credit.PricedSpread;
import vn.t3tarot.api.credit.RewardCap;
import vn.t3tarot.api.credit.shared.policy.PricingPolicy;
import vn.t3tarot.api.credit.wallet.dto.response.WalletResponse;

class WalletFacadeTest {

    private final ViewWallet viewWallet = mock(ViewWallet.class);
    private final ChargeCredit chargeCredit = mock(ChargeCredit.class);
    private final RefundCredit refundCredit = mock(RefundCredit.class);
    private final RewardCredit rewardCredit = mock(RewardCredit.class);
    private final RecordUserActivity recordUserActivity = mock(RecordUserActivity.class);
    private final WalletFacade facade = new WalletFacade(
            viewWallet,
            chargeCredit,
            refundCredit,
            rewardCredit,
            recordUserActivity,
            new PricingPolicy(CreditTestProperties.defaults()));

    @Test
    void returnsTheWalletTheUseCaseBuilt() {
        WalletResponse wallet = mock(WalletResponse.class);
        when(viewWallet.execute(USER_A)).thenReturn(wallet);

        assertThat(facade.view(USER_A)).isSameAs(wallet);
    }

    @Test
    void returnsTheChargeResultTheUseCaseProduced() {
        CreditChargeResult charged = new CreditChargeResult(CreditChargeOutcome.CHARGED, 40, 0);
        when(chargeCredit.execute(USER_A, 10, KEY, READING_OF_USER_A, "v1")).thenReturn(charged);

        assertThat(facade.charge(USER_A, 10, KEY, READING_OF_USER_A, "v1")).isSameAs(charged);
    }

    @Test
    void returnsTheRefundResultTheUseCaseProduced() {
        CreditRefundResult refunded = new CreditRefundResult(CreditRefundOutcome.REFUNDED, 50, 0);
        when(refundCredit.execute(USER_A, READING_OF_USER_A, KEY)).thenReturn(refunded);

        assertThat(facade.refund(USER_A, READING_OF_USER_A, KEY)).isSameAs(refunded);
    }

    @Test
    void returnsTheRewardResultTheUseCaseProduced() {
        RewardCap cap = RewardCap.none();
        CreditRewardResult rewarded = new CreditRewardResult(CreditRewardOutcome.REWARDED, 2, 52, false);
        when(rewardCredit.execute(USER_A, 2, "daily:flip:2026-12-10", KEY, cap)).thenReturn(rewarded);

        assertThat(facade.reward(USER_A, 2, "daily:flip:2026-12-10", KEY, cap)).isSameAs(rewarded);
    }

    @Test
    void delegatesActivityRecording() {
        facade.recordActivity(USER_A);

        verify(recordUserActivity).execute(USER_A);
    }

    @Test
    void quotesThroughThePricingPolicy() {
        PriceQuote quote = facade.quote(PricedSpread.FIVE_CARD, 2);

        assertThat(quote.cost()).isEqualTo(25);
        assertThat(quote.priceVersion()).isEqualTo(CreditTestProperties.PRICE_VERSION);
    }
}
