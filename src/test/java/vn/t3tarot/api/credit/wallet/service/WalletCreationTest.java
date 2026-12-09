package vn.t3tarot.api.credit.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.LAST_MILLI_OF_DAY;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.USER_A;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.operation;
import static vn.t3tarot.api.credit.wallet.service.WalletServiceTestSupport.rulesAt;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.entity.WalletOperation;
import vn.t3tarot.api.credit.wallet.enumeration.WalletOperationStatus;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;

class WalletCreationTest {

    private final CreditWalletHotPathRepository wallets = mock(CreditWalletHotPathRepository.class);
    private final WalletCreation creation = new WalletCreation(wallets);
    private final SettlementRules rules = rulesAt(LAST_MILLI_OF_DAY);

    @Test
    void doesNotCreateAnythingWhenTheWalletAlreadyAnswers() {
        WalletOperation existing = operation(WalletOperationStatus.SETTLED, 50, 0);

        Optional<WalletOperation> result = creation.runCreatingIfAbsent(USER_A, rules, () -> Optional.of(existing));

        assertThat(result).containsSame(existing);
        verify(wallets, never()).createIfAbsent(USER_A, rules);
    }

    @Test
    void createsTheWalletAndRunsTheOperationAgainWhenTheFirstRunFindsNone() {
        AtomicInteger calls = new AtomicInteger();
        WalletOperation created = operation(WalletOperationStatus.SETTLED, 50, 0);

        Optional<WalletOperation> result = creation.runCreatingIfAbsent(
                USER_A, rules, () -> calls.incrementAndGet() == 1 ? Optional.empty() : Optional.of(created));

        assertThat(result).containsSame(created);
        assertThat(calls).hasValue(2);
        verify(wallets).createIfAbsent(USER_A, rules);
    }

    @Test
    void returnsEmptyWhenTheWalletCannotBeCreated() {
        Optional<WalletOperation> result = creation.runCreatingIfAbsent(USER_A, rules, Optional::empty);

        assertThat(result).isEmpty();
        verify(wallets).createIfAbsent(USER_A, rules);
    }
}
