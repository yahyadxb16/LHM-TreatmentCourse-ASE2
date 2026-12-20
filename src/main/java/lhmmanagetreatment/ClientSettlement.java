package lhmmanagetreatment;

import java.math.BigDecimal;

public final class ClientSettlement implements SettlementMethod {
    @Override public PaymentResult settle(BigDecimal amount, String courseId, String policyId) {
        Money.required(courseId, "Course ID");
        if (policyId != null) throw new IllegalArgumentException("Client settlement has no policy");
        return new PaymentResult(amount, amount);
    }
}
