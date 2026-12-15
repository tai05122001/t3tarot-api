package vn.t3tarot.api.credit.wallet.dto.response;

import vn.t3tarot.api.credit.PricedSpread;

public record SpreadPriceResponse(PricedSpread spreadType, int cardCount, long cost) {
}
