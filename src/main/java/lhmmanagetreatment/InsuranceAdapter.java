package lhmmanagetreatment;

import java.math.BigDecimal;
import java.util.Map;
import java.util.LinkedHashMap;

public final class InsuranceAdapter implements IInsuranceService {
    private final Map<String, InsurancePolicy> policies = new LinkedHashMap<>();
    public void register(InsurancePolicy policy) {
        if (policies.putIfAbsent(policy.policyId(), policy) != null)
            throw new IllegalArgumentException("Duplicate policy");
    }
    public InsurancePolicy getPolicy(String policyId) {
        InsurancePolicy policy = policies.get(policyId);
        if (policy == null) throw new IllegalArgumentException("Unknown insurance policy");
        return policy;
    }
    @Override public CoverageDecision assessCoverage(String policyId, ServiceType serviceType, BigDecimal amount) {
        InsurancePolicy policy = getPolicy(policyId);
        BigDecimal base = Money.exactAmount(amount);
        BigDecimal surcharge = Money.amount(base.multiply(policy.surchargeRate()));
        return new CoverageDecision(policyId, serviceType, base, policy.assessCoverage(base), surcharge);
    }
}
