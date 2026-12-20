package lhmmanagetreatment;

import java.math.BigDecimal;

public record InsurancePolicy(String policyId, String clientId, BigDecimal coverageRate,
                              BigDecimal surchargeRate, boolean active) {
    public InsurancePolicy {
        policyId = Money.required(policyId, "Policy ID");
        clientId = Money.required(clientId, "Client ID");
        coverageRate = Money.rate(coverageRate);
        surchargeRate = Money.rate(surchargeRate);
    }
    public BigDecimal assessCoverage(BigDecimal amount) {
        if (!active) throw new IllegalStateException("Inactive insurance policy");
        return Money.amount(Money.exactAmount(amount).multiply(coverageRate));
    }
}
