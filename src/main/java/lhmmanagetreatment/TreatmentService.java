package lhmmanagetreatment;

import java.math.BigDecimal;
import java.util.Objects;

public record TreatmentService(String serviceId, ServiceType serviceType, BigDecimal baseFee,
                               BigDecimal externalFee, int quantity) {
    public TreatmentService {
        serviceId = Money.required(serviceId, "Service ID");
        Objects.requireNonNull(serviceType, "Service type");
        baseFee = Money.exactAmount(baseFee);
        externalFee = Money.exactAmount(externalFee);
        if (quantity < 1) throw new IllegalArgumentException("Quantity must be positive");
        if (serviceType != ServiceType.VACCINATION && quantity != 1)
            throw new IllegalArgumentException("Only vaccination quantities may exceed one");
        if (serviceType != ServiceType.PROCEDURE && externalFee.signum() != 0)
            throw new IllegalArgumentException("External provider fee applies to procedures");
    }
    public static TreatmentService consultation(String id, BigDecimal fee) {
        return new TreatmentService(id, ServiceType.CONSULTATION, fee, Money.zero(), 1);
    }
    public static TreatmentService procedure(String id, BigDecimal fee, BigDecimal providerFee) {
        return new TreatmentService(id, ServiceType.PROCEDURE, fee, providerFee, 1);
    }
    public static TreatmentService vaccination(String id, BigDecimal fee, int doses) {
        return new TreatmentService(id, ServiceType.VACCINATION, fee, Money.zero(), doses);
    }
    public BigDecimal agreedFee() {
        return switch (serviceType) {
            case CONSULTATION -> ChargePricing.consultation(baseFee);
            case PROCEDURE -> ChargePricing.procedure(baseFee, externalFee);
            case VACCINATION -> ChargePricing.vaccination(baseFee, quantity);
        };
    }
    public TreatmentService updateFee(BigDecimal fee) {
        return new TreatmentService(serviceId, serviceType, fee, externalFee, quantity);
    }
}
