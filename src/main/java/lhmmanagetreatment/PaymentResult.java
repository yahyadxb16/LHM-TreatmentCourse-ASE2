package lhmmanagetreatment;

import java.math.BigDecimal;

public record PaymentResult(BigDecimal amountDue, BigDecimal amountSettled) {
    public PaymentResult {
        amountDue = Money.exactAmount(amountDue);
        amountSettled = Money.exactAmount(amountSettled);
        if (amountSettled.compareTo(amountDue) > 0)
            throw new IllegalArgumentException("Settlement exceeds amount due");
    }
    public BigDecimal balance() { return amountDue.subtract(amountSettled); }
    public PaymentStatus status() {
        if (balance().signum() == 0) return PaymentStatus.SETTLED;
        return amountSettled.signum() == 0 ? PaymentStatus.PENDING : PaymentStatus.PART_SETTLED;
    }
}
