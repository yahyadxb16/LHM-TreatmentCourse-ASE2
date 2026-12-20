package lhmmanagetreatment;

import java.math.BigDecimal;
public final class ProcedureCharge extends TreatmentCharge {
    private final BigDecimal providerFee;
    public ProcedureCharge(BigDecimal baseFee, BigDecimal providerFee, SettlementMethod settlement) {
        super(baseFee, settlement);
        this.providerFee = Money.exactAmount(providerFee);
    }
    @Override public BigDecimal calculateAmount() { return ChargePricing.procedure(baseFee, providerFee); }
}
