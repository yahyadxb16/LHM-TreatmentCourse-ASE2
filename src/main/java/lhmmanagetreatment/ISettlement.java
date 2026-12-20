package lhmmanagetreatment;
import java.math.BigDecimal;
public interface ISettlement {
    PaymentResult settle(BigDecimal amount, String courseId, String policyId);
}
