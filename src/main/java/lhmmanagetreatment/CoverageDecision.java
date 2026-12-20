package lhmmanagetreatment;

import java.math.BigDecimal;
import java.util.Objects;

public record CoverageDecision(String policyId, ServiceType serviceType,
                               BigDecimal serviceAmount, BigDecimal coveredAmount,
                               BigDecimal surcharge) {
    public CoverageDecision {
        policyId = Money.required(policyId, "Policy ID");
        Objects.requireNonNull(serviceType, "Service type");
        serviceAmount = Money.exactAmount(serviceAmount);
        coveredAmount = Money.exactAmount(coveredAmount);
        surcharge = Money.exactAmount(surcharge);
        if (coveredAmount.compareTo(serviceAmount) > 0)
            throw new IllegalArgumentException("Coverage cannot exceed the service amount");
    }
    public BigDecimal amountDue() { return serviceAmount.add(surcharge); }
    public BigDecimal outstanding() { return amountDue().subtract(coveredAmount); }
}
