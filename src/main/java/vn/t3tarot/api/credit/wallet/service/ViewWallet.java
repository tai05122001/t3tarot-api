package vn.t3tarot.api.credit.wallet.service;

import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.t3tarot.api.common.constant.CommonErrorCode;
import vn.t3tarot.api.common.error.ApiException;
import vn.t3tarot.api.credit.shared.config.CreditProperties;
import vn.t3tarot.api.credit.shared.policy.PricingPolicy;
import vn.t3tarot.api.credit.wallet.dto.response.PriceListResponse;
import vn.t3tarot.api.credit.wallet.dto.response.WalletResponse;
import vn.t3tarot.api.credit.wallet.entity.SettlementRules;
import vn.t3tarot.api.credit.wallet.entity.WalletOperation;
import vn.t3tarot.api.credit.wallet.repository.CreditWalletHotPathRepository;
import vn.t3tarot.api.credit.wallet.repository.UserActivityHotPathRepository;

@Component
@RequiredArgsConstructor
@Transactional
class ViewWallet {

    private final SettlementRulesFactory rulesFactory;
    private final WalletCreation walletCreation;
    private final CreditWalletHotPathRepository wallets;
    private final UserActivityHotPathRepository activity;
    private final CreditProperties properties;
    private final PricingPolicy pricingPolicy;

    WalletResponse execute(UUID userId) {
        SettlementRules rules = rulesFactory.current();
        WalletOperation wallet = walletCreation
                .runCreatingIfAbsent(userId, rules, () -> wallets.settle(userId, rules))
                .orElseThrow(() -> new ApiException(CommonErrorCode.FORBIDDEN));
        LocalDate nextGrantDate = wallet.cycleStart().plusDays(properties.cycleDays());
        boolean isEligible = activity.existsBetween(
                userId, nextGrantDate.minusDays(properties.maxInactiveDays()), nextGrantDate);
        return new WalletResponse(
                wallet.freeBalance(),
                wallet.paidBalance(),
                wallet.totalBalance(),
                wallet.cycleNo(),
                wallet.cycleStart(),
                nextGrantDate.minusDays(1),
                nextGrantDate,
                properties.grantTokens(),
                isEligible,
                PriceListResponse.from(pricingPolicy));
    }
}
