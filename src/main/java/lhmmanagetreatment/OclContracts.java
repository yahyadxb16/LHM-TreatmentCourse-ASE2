package lhmmanagetreatment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

final class OclContracts {
    private OclContracts() { }
    static void require(boolean condition, String rule) {
        if (!condition) throw new IllegalStateException(rule);
    }
    static void uniqueServices(List<TreatmentService> services) {
        if (services.stream().map(TreatmentService::serviceId).distinct().count() != services.size())
            throw new IllegalArgumentException("UniqueServiceIds");
        if (services.stream().anyMatch(s -> s.serviceId().startsWith("RESTART:")))
            throw new IllegalArgumentException("Reserved service ID prefix");
    }
    static void validEnd(LocalDate start, LocalDate end) {
        if (end == null || end.isBefore(start)) throw new IllegalArgumentException("ValidDateRange");
    }
    static void activation(TreatmentCourse c, CostEstimate estimate) {
        require(c.getStatus() == CourseStatus.DRAFT, "ActivateDraftOnly");
        require(c.isHistoryReviewed(), "HistoryReviewedBeforeActivation");
        require(!c.getServices().isEmpty(), "ActiveHasServices");
        require(estimate != null && estimate.approval() == ApprovalStatus.ACCEPTED
                && estimate.services().equals(c.getServices()), "ActiveHasAcceptedEstimate");
    }
    static void completion(TreatmentCourse c, BigDecimal cost, LocalDate date) {
        require(c.getStatus() == CourseStatus.ACTIVE, "CompleteActiveOnly");
        require(c.getPendingChange() == null, "NoPendingAmendment");
        Money.exactAmount(cost);
        validEnd(c.getStartDate(), date);
    }
    static void invariant(TreatmentCourse c) {
        uniqueServices(c.getServices());
        validEnd(c.getStartDate(), c.getExpectedEnd());
        require(c.getClient() != null, "ExactlyOneClient");
        if (c.getStatus() == CourseStatus.ACTIVE || c.getStatus() == CourseStatus.COMPLETED) {
            require(c.isHistoryReviewed(), "HistoryReviewedBeforeActivation");
            require(!c.getServices().isEmpty(), "ActiveHasServices");
            CostEstimate e = c.getAgreedEstimate();
            require(e != null && e.approval() == ApprovalStatus.ACCEPTED
                    && e.services().equals(c.getServices())
                    && e.restartFees().compareTo(c.getRestartFeeTotal()) == 0, "ActiveHasAcceptedEstimate");
        }
        boolean completed = c.getStatus() == CourseStatus.COMPLETED;
        require(completed ? c.getActualEnd() != null && c.getFinalCost() != null
                : c.getActualEnd() == null && c.getFinalCost() == null, "CompletionValues");
        if (completed) {
            validEnd(c.getStartDate(), c.getActualEnd());
            Money.exactAmount(c.getFinalCost());
        }
        require(c.getRestartFees().stream().map(RestartFee::eventId).distinct().count()
                == c.getRestartFees().size(), "UniqueRestartEvent");
    }
}
