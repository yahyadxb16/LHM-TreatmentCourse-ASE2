package lhmmanagetreatment;

import java.math.BigDecimal;

public interface IInsuranceService {
    CoverageDecision assessCoverage(String policyId, ServiceType serviceType, BigDecimal amount);
}
