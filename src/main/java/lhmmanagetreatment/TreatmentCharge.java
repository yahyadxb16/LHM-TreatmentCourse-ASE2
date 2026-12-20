package lhmmanagetreatment;

import java.math.BigDecimal;
import java.util.Objects;

public abstract class TreatmentCharge {
    protected final BigDecimal baseFee;
    private final SettlementMethod settlement;
    protected TreatmentCharge(BigDecimal baseFee, SettlementMethod settlement) {
        this.baseFee = Money.exactAmount(baseFee);
        this.settlement = Objects.requireNonNull(settlement);
    }
    public abstract BigDecimal calculateAmount();
    public final PaymentResult settle(String courseId, String policyId) {
        return settlement.settle(calculateAmount(), courseId, policyId);
    }
}
