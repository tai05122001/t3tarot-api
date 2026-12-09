package vn.t3tarot.api.credit.wallet.dto.response;

import java.time.LocalDate;

public record WalletResponse(
        long freeBalance,
        long paidBalance,
        long totalBalance,
        int cycleNo,
        LocalDate cycleStartDate,
        LocalDate cycleEndDate,
        LocalDate nextGrantDate,
        long nextGrantTokens,
        boolean isNextGrantEligible,
        PriceListResponse pricing) {
}
