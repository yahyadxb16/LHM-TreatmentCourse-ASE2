package lhmmanagetreatment;

import java.math.BigDecimal;

final class ChargePricing {
    private ChargePricing() { }
    static BigDecimal consultation(BigDecimal fee) { return fee; }
    static BigDecimal procedure(BigDecimal fee, BigDecimal providerFee) { return fee.add(providerFee); }
    static BigDecimal vaccination(BigDecimal fee, int quantity) {
        return fee.multiply(BigDecimal.valueOf(quantity));
    }
}
