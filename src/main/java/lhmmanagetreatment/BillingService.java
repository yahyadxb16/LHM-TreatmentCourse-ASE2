package lhmmanagetreatment;

import java.math.BigDecimal;
import java.util.List;

public final class BillingService implements IBilling {
    static TreatmentCharge chargeFor(TreatmentService service, SettlementMethod settlement) {
        return switch (service.serviceType()) {
            case CONSULTATION -> new ConsultationCharge(service.baseFee(), settlement);
            case PROCEDURE -> new ProcedureCharge(service.baseFee(), service.externalFee(), settlement);
            case VACCINATION -> new VaccinationCharge(service.baseFee(), service.quantity(), settlement);
        };
    }
    @Override public TreatmentCharge createCharge(TreatmentService service, SettlementMethod settlement) {
        return chargeFor(service, settlement);
    }
    @Override public BigDecimal calculateEstimate(List<TreatmentService> services, BigDecimal restartFees) {
        return CostEstimate.calculateTotal(services, restartFees);
    }
}
