package lhmmanagetreatment;

import java.math.BigDecimal;

public record PaymentRecord(String paymentId, String serviceId, String method, PaymentResult result) {
    public PaymentRecord {
        paymentId = Money.required(paymentId, "Payment ID");
        serviceId = Money.required(serviceId, "Service ID");
        method = Money.required(method, "Method");
        java.util.Objects.requireNonNull(result);
    }
    public BigDecimal amountSettled() { return result.amountSettled(); }
    public PaymentStatus status() { return result.status(); }
}
