package lhmmanagetreatment;

import java.math.BigDecimal;
import java.util.Objects;

public final class InsuranceSettlement implements SettlementMethod {
    private final IInsuranceService insuranceService;
    private final ServiceType serviceType;
    public InsuranceSettlement(IInsuranceService insuranceService, ServiceType serviceType) {
        this.insuranceService = Objects.requireNonNull(insuranceService);
        this.serviceType = Objects.requireNonNull(serviceType);
    }
    @Override public PaymentResult settle(BigDecimal amount, String courseId, String policyId) {
        Money.required(courseId, "Course ID");
        CoverageDecision decision = insuranceService.assessCoverage(
                Money.required(policyId, "Policy ID"), serviceType, amount);
        if (!policyId.trim().equals(decision.policyId()) || serviceType != decision.serviceType()
                || Money.exactAmount(amount).compareTo(decision.serviceAmount()) != 0)
            throw new IllegalStateException("Coverage decision does not match the requested service");
        return new PaymentResult(decision.amountDue(), decision.coveredAmount());
    }
}
