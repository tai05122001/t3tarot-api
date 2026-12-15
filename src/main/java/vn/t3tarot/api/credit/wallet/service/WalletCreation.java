package vn.t3tarot.api.credit.wallet.service;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;

@Component
@RequiredArgsConstructor
class WalletCreation {

    private final CreditWalletHotPathRepository wallets;

    <T> Optional<T> runCreatingIfAbsent(UUID userId, SettlementRules rules, Supplier<Optional<T>> operation) {
        Optional<T> result = operation.get();
        if (result.isPresent()) {
            return result;
        }
        wallets.createIfAbsent(userId, rules);
        return operation.get();
    }
}
