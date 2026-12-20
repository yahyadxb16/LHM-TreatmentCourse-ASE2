package lhmmanagetreatment;

import java.math.BigDecimal;
import java.util.List;
public interface IBilling {
    BigDecimal calculateEstimate(List<TreatmentService> services, BigDecimal restartFees);
    TreatmentCharge createCharge(TreatmentService service, SettlementMethod settlement);
}
