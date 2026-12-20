package lhmmanagetreatment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class TreatmentCourse {
    private final String courseId;
    private final Client client;
    private final Practitioner contactPractitioner;
    private final LocalDate startDate;
    private LocalDate expectedEnd;
    private LocalDate actualEnd;
    private BigDecimal finalCost;
    private CourseStatus status = CourseStatus.DRAFT;
    private MedicalHistory history;
    private String reviewedBy;
    private Instant reviewedOn;
    private List<TreatmentService> services = List.of();
    private final List<CostEstimate> estimates = new ArrayList<>();
    private CostEstimate agreedEstimate;
    private CourseChange pendingChange;
    private final List<PractitionerAssignment> assignments = new ArrayList<>();
    private final List<RestartFee> restartFees = new ArrayList<>();
    private final List<PaymentRecord> payments = new ArrayList<>();
    private final List<AuditEntry> audit = new ArrayList<>();
    private long version = 0;

    TreatmentCourse(String courseId, Client client, Practitioner practitioner, LocalDate start, LocalDate end) {
        this.courseId = Money.required(courseId, "Course ID");
        this.client = Objects.requireNonNull(client);
        this.contactPractitioner = Objects.requireNonNull(practitioner);
        this.startDate = Objects.requireNonNull(start);
        OclContracts.validEnd(start, end);
        this.expectedEnd = end;
        OclContracts.invariant(this);
    }

    public String getCourseId() { return courseId; }
    public Client getClient() { return client; }
    public Practitioner getContactPractitioner() { return contactPractitioner; }
    public CourseStatus getStatus() { return status; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getExpectedEnd() { return expectedEnd; }
    public LocalDate getActualEnd() { return actualEnd; }
    public BigDecimal getFinalCost() { return finalCost; }
    public long getVersion() { return version; }
    public MedicalHistory getHistory() { return history; }
    public boolean isHistoryReviewed() { return reviewedBy != null && reviewedOn != null; }
    public String getReviewedBy() { return reviewedBy; }
    public Instant getReviewedOn() { return reviewedOn; }
    public List<TreatmentService> getServices() { return List.copyOf(services); }
    public List<CostEstimate> getEstimates() { return List.copyOf(estimates); }
    public CostEstimate getAgreedEstimate() { return agreedEstimate; }
    public CourseChange getPendingChange() { return pendingChange; }
    public List<PractitionerAssignment> getAssignments() { return List.copyOf(assignments); }
    public List<RestartFee> getRestartFees() { return List.copyOf(restartFees); }
    public List<PaymentRecord> getPayments() { return List.copyOf(payments); }
    public List<AuditEntry> getAudit() { return List.copyOf(audit); }
    public BigDecimal getRestartFeeTotal() {
        return restartFees.stream().map(RestartFee::amount).reduce(Money.zero(), BigDecimal::add);
    }

    public CostEstimate latestEstimate() { return estimates.isEmpty() ? null : estimates.get(estimates.size() - 1); }

    void replaceHistory(MedicalHistory value) {
        OclContracts.require(status == CourseStatus.DRAFT, "History refresh requires draft");
        history = value;
        reviewedBy = null;
        reviewedOn = null;
    }
    void reviewHistory(String practitionerId, Instant now, boolean alertAcknowledged) {
        OclContracts.require(status == CourseStatus.DRAFT, "Review requires draft");
        OclContracts.require(history != null, "Medical history unavailable");
        OclContracts.require(!history.hasAlert() || alertAcknowledged, "Allergy alert requires practitioner acknowledgement");
        reviewedBy = practitionerId;
        reviewedOn = now;
    }
    void addService(TreatmentService service) {
        OclContracts.require(status == CourseStatus.DRAFT, "Only draft services can be added directly");
        List<TreatmentService> proposed = new ArrayList<>(services);
        proposed.add(Objects.requireNonNull(service));
        OclContracts.uniqueServices(proposed);
        rejectPendingEstimate();
        services = List.copyOf(proposed);
    }
    void reviseDuration(LocalDate date) {
        OclContracts.require(status == CourseStatus.DRAFT, "Active changes require updateCourse");
        OclContracts.validEnd(startDate, date);
        expectedEnd = date;
    }
    void submitEstimate(CostEstimate estimate) {
        OclContracts.require(status == CourseStatus.DRAFT, "Estimate requires a draft");
        OclContracts.require(!services.isEmpty(), "At least one service required");
        rejectPendingEstimate();
        estimates.add(estimate);
    }
    private CostEstimate requirePendingEstimate(String estimateId) {
        CostEstimate pending = latestEstimate();
        OclContracts.require(pending != null && pending.approval() == ApprovalStatus.PENDING, "No pending estimate");
        OclContracts.require(pending.estimateId().equals(estimateId), "StaleEstimateDecision");
        return pending;
    }
    void approveEstimate(String estimateId) {
        CostEstimate pending = requirePendingEstimate(estimateId);
        CostEstimate accepted = pending.accept();
        OclContracts.activation(this, accepted);
        estimates.set(estimates.size() - 1, accepted);
        agreedEstimate = accepted;
        activate();
    }
    void activate() {
        OclContracts.activation(this, agreedEstimate);
        status = CourseStatus.ACTIVE;
    }
    void rejectEstimate(String estimateId) {
        OclContracts.require(status == CourseStatus.DRAFT, "Estimate rejection requires draft");
        requirePendingEstimate(estimateId);
        rejectPendingEstimate();
    }
    private void rejectPendingEstimate() {
        CostEstimate estimate = latestEstimate();
        if (estimate != null && estimate.approval() == ApprovalStatus.PENDING)
            estimates.set(estimates.size() - 1, estimate.reject());
    }
    void addAssignment(PractitionerAssignment assignment) {
        OclContracts.require(status == CourseStatus.ACTIVE, "Assignment requires active course");
        OclContracts.require(assignments.stream().noneMatch(a -> a.assignmentId().equals(assignment.assignmentId())
                || a.practitioner().practitionerId().equals(assignment.practitioner().practitionerId())),
                "Duplicate assignment");
        assignments.add(assignment);
    }
    void releaseAssignment(String assignmentId) {
        OclContracts.require(status == CourseStatus.ACTIVE, "Release requires active course");
        if (!assignments.removeIf(a -> a.assignmentId().equals(assignmentId)))
            throw new IllegalArgumentException("Unknown assignment");
    }
    void proposeChange(CourseChange change, CostEstimate proposed) {
        OclContracts.require(status == CourseStatus.ACTIVE && pendingChange == null, "Active course without pending change required");
        OclContracts.validEnd(startDate, change.expectedEnd());
        OclContracts.uniqueServices(change.services());
        OclContracts.require(!change.services().isEmpty(), "ActiveHasServices");
        OclContracts.require(!services.equals(change.services()) || !expectedEnd.equals(change.expectedEnd()), "No change proposed");
        for (TreatmentService old : services) {
            if (payments.stream().anyMatch(p -> p.serviceId().equals(old.serviceId())) && !change.services().contains(old))
                throw new IllegalStateException("Settled or billed services cannot be removed or repriced");
        }
        if (agreedEstimate.total().compareTo(proposed.total()) == 0) {
            CostEstimate accepted = proposed.accept();
            estimates.add(accepted);
            applyChange(change, accepted);
        } else {
            pendingChange = change;
            estimates.add(proposed);
        }
    }
    void decideChange(String estimateId, boolean accepted) {
        OclContracts.require(status == CourseStatus.ACTIVE && pendingChange != null, "No pending amendment");
        CostEstimate pending = requirePendingEstimate(estimateId);
        CostEstimate decision = accepted ? pending.accept() : pending.reject();
        estimates.set(estimates.size() - 1, decision);
        if (accepted) applyChange(pendingChange, decision);
        pendingChange = null;
    }
    private void applyChange(CourseChange change, CostEstimate estimate) {
        services = List.copyOf(change.services());
        expectedEnd = change.expectedEnd();
        agreedEstimate = estimate;
    }
    void cancel() {
        OclContracts.require(status == CourseStatus.ACTIVE, "CancelActiveOnly");
        if (pendingChange != null) decideChange(latestEstimate().estimateId(), false);
        status = CourseStatus.CANCELLED;
    }
    void restart(RestartFee fee, String estimateId) {
        OclContracts.require(status == CourseStatus.CANCELLED, "RestartCancelledOnly");
        OclContracts.require(restartFees.stream().noneMatch(f -> f.eventId().equals(fee.eventId())), "UniqueRestartEvent");
        OclContracts.require(isHistoryReviewed() && !services.isEmpty() && agreedEstimate != null, "Restart requires reviewed agreed course");
        BigDecimal fees = getRestartFeeTotal().add(fee.amount());
        CostEstimate accepted = new CostEstimate(estimateId, services, fees,
                CostEstimate.calculateTotal(services, fees), ApprovalStatus.ACCEPTED);
        restartFees.add(fee);
        estimates.add(accepted);
        agreedEstimate = accepted;
        status = CourseStatus.ACTIVE;
    }
    void complete(BigDecimal cost, LocalDate date) {
        OclContracts.completion(this, cost, date);
        finalCost = Money.exactAmount(cost);
        actualEnd = date;
        status = CourseStatus.COMPLETED;
    }
    void recordSettlement(PaymentRecord record) {
        OclContracts.require(status == CourseStatus.ACTIVE || status == CourseStatus.COMPLETED, "Settlement requires agreed course");
        OclContracts.require(pendingChange == null, "Decide pending amendment first");
        OclContracts.require(payments.stream().noneMatch(p -> p.paymentId().equals(record.paymentId())), "Duplicate payment ID");
        payments.add(record);
    }
    void audit(String actor, String action, String reason, Instant now) {
        OclContracts.invariant(this);
        audit.add(new AuditEntry(actor, action, reason, now, ++version));
    }
}
