package vn.t3tarot.api.credit.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.LAST_MILLI_OF_DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.USER_A;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.rulesFactoryAt;

import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.CreditTestProperties;
import vn.t3tarot.api.credit.shared.policy.PricingPolicy;
import vn.t3tarot.api.credit.wallet.dto.response.WalletResponse;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.entity.WalletOperation;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;
import vn.t3tarot.api.credit.wallet.repository.UserActivityHotPathRepository;

class ViewWalletTest {

    private final CreditWalletHotPathRepository wallets = mock(CreditWalletHotPathRepository.class);
    private final UserActivityHotPathRepository activity = mock(UserActivityHotPathRepository.class);
    private final ViewWallet viewWallet = new ViewWallet(
            rulesFactoryAt(LAST_MILLI_OF_DAY),
            new WalletCreation(wallets),
            wallets,
            activity,
            CreditTestProperties.defaults(),
            new PricingPolicy(CreditTestProperties.defaults()));

    private void stubSettle(Optional<WalletOperation> result) {
        when(wallets.settle(eq(USER_A), any(SettlementRules.class))).thenReturn(result);
    }

    @Test
    void describesTheCycleTheNextGrantAndThePriceList() {
        stubSettle(Optional.of(new WalletOperation(WalletOperationStatus.SETTLED, 30, 20, 3, DAY)));
        when(activity.existsBetween(USER_A, DAY, DAY.plusDays(7))).thenReturn(true);

        WalletResponse response = viewWallet.execute(USER_A);

        assertThat(response.freeBalance()).isEqualTo(30);
        assertThat(response.paidBalance()).isEqualTo(20);
        assertThat(response.totalBalance()).isEqualTo(50);
        assertThat(response.cycleNo()).isEqualTo(3);
        assertThat(response.cycleStartDate()).isEqualTo(LocalDate.of(2026, 11, 21));
        assertThat(response.cycleEndDate()).isEqualTo(LocalDate.of(2026, 11, 27));
        assertThat(response.nextGrantDate()).isEqualTo(LocalDate.of(2026, 11, 28));
        assertThat(response.nextGrantTokens()).isEqualTo(50);
        assertThat(response.isNextGrantEligible()).isTrue();
        assertThat(response.pricing().spreads()).hasSize(4);
        assertThat(response.pricing().priceVersion()).isEqualTo(CreditTestProperties.PRICE_VERSION);
    }

    @Test
    void reportsNotEligibleWhenNoActivityFallsInTheLookbackWindow() {
        stubSettle(Optional.of(new WalletOperation(WalletOperationStatus.SETTLED, 50, 0, 1, DAY)));
        when(activity.existsBetween(USER_A, DAY, DAY.plusDays(7))).thenReturn(false);

        assertThat(viewWallet.execute(USER_A).isNextGrantEligible()).isFalse();
    }

    @Test
    void createsTheWalletWhenTheFirstSettleFindsNone() {
        when(wallets.settle(eq(USER_A), any(SettlementRules.class)))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new WalletOperation(WalletOperationStatus.SETTLED, 50, 0, 1, DAY)));

        assertThat(viewWallet.execute(USER_A).freeBalance()).isEqualTo(50);
        verify(wallets).createIfAbsent(eq(USER_A), any(SettlementRules.class));
    }

    @Test
    void answersForbiddenWhenTheAccountCannotOwnAWallet() {
        stubSettle(Optional.empty());

        assertThatThrownBy(() -> viewWallet.execute(USER_A))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getErrorCode())
                        .isEqualTo(CommonErrorCode.FORBIDDEN));
    }
}
