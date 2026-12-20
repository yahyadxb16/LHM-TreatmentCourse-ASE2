package lhmmanagetreatment;

import java.math.BigDecimal;
public final class ConsultationCharge extends TreatmentCharge {
    public ConsultationCharge(BigDecimal baseFee, SettlementMethod settlement) { super(baseFee, settlement); }
    @Override public BigDecimal calculateAmount() { return ChargePricing.consultation(baseFee); }
}
