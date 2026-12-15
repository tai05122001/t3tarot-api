package vn.t3tarot.api.credit;

import java.util.Objects;

public record PriceQuote(long cost, String priceVersion) {

    public PriceQuote {
        Objects.requireNonNull(priceVersion, "priceVersion");
    }
}
