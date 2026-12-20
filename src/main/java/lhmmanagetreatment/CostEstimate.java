package lhmmanagetreatment;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public record CostEstimate(String estimateId, List<TreatmentService> services, BigDecimal restartFees,
                           BigDecimal total, ApprovalStatus approval) {
    public CostEstimate {
        estimateId = Money.required(estimateId, "Estimate ID");
        services = List.copyOf(services);
        restartFees = Money.exactAmount(restartFees);
        total = Money.exactAmount(total);
        Objects.requireNonNull(approval, "Approval");
        if (calculateTotal(services, restartFees).compareTo(total) != 0)
            throw new IllegalArgumentException("Estimate does not match itemised charges");
    }
    public static BigDecimal calculateTotal(List<TreatmentService> services, BigDecimal restartFees) {
        return services.stream().map(TreatmentService::agreedFee).reduce(Money.exactAmount(restartFees), BigDecimal::add);
    }
    public BigDecimal calculateTotal() { return calculateTotal(services, restartFees); }
    public CostEstimate accept() { return decide(ApprovalStatus.ACCEPTED); }
    public CostEstimate reject() { return decide(ApprovalStatus.REJECTED); }
    private CostEstimate decide(ApprovalStatus decision) {
        if (approval != ApprovalStatus.PENDING) throw new IllegalStateException("Estimate already decided");
        return new CostEstimate(estimateId, services, restartFees, total, decision);
    }
}
