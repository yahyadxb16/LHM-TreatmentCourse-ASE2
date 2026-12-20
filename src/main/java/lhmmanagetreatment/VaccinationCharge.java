package lhmmanagetreatment;

import java.math.BigDecimal;
public final class VaccinationCharge extends TreatmentCharge {
    private final int doses;
    public VaccinationCharge(BigDecimal baseFee, int doses, SettlementMethod settlement) {
        super(baseFee, settlement);
        if (doses < 1) throw new IllegalArgumentException("At least one dose required");
        this.doses = doses;
    }
    @Override public BigDecimal calculateAmount() { return ChargePricing.vaccination(baseFee, doses); }
}
