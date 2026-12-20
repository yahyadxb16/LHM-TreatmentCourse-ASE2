package lhmmanagetreatment;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class TreatmentManager implements ITreatmentCourse {
    private final Map<String, Client> clients = new LinkedHashMap<>();
    private final Map<String, Practitioner> practitioners = new LinkedHashMap<>();
    private final Map<String, TreatmentCourse> courses = new LinkedHashMap<>();
    private final MedicalRecordGateway recordGateway;
    private final IBilling billing;
    private final IAllocation allocation;
    private final InsuranceAdapter insurance;
    private final Clock clock;
    private final BigDecimal restartFee;

    public TreatmentManager(MedicalRecordGateway recordGateway, IBilling billing, IAllocation allocation,
                            InsuranceAdapter insurance, Clock clock, BigDecimal restartFee) {
        this.recordGateway = Objects.requireNonNull(recordGateway);
        this.billing = Objects.requireNonNull(billing);
        this.allocation = Objects.requireNonNull(allocation);
        this.insurance = Objects.requireNonNull(insurance);
        this.clock = Objects.requireNonNull(clock);
        this.restartFee = Money.exactAmount(restartFee);
    }
    public synchronized void registerClient(Client client) {
        if (practitioners.containsKey(client.clientId()) || clients.putIfAbsent(client.clientId(), client) != null)
            throw new IllegalArgumentException("Duplicate actor ID");
    }
    public synchronized void registerPractitioner(Practitioner practitioner) {
        if (clients.containsKey(practitioner.practitionerId()) || practitioners.putIfAbsent(practitioner.practitionerId(), practitioner) != null)
            throw new IllegalArgumentException("Duplicate actor ID");
    }
    public synchronized void registerPolicy(InsurancePolicy policy) {
        lookup(clients, policy.clientId(), "Client");
        insurance.register(policy);
    }
    private static <T> T lookup(Map<String, T> map, String id, String name) {
        T value = map.get(id);
        if (value == null) throw new IllegalArgumentException("Unknown " + name + ": " + id);
        return value;
    }
    private TreatmentCourse course(String id) { return lookup(courses, id, "course"); }
    private void contact(TreatmentCourse c, String actor) {
        if (!c.getContactPractitioner().practitionerId().equals(actor))
            throw new SecurityException("Contact practitioner required");
    }
    private void client(TreatmentCourse c, String actor) {
        if (!c.getClient().clientId().equals(actor)) throw new SecurityException("Course client required");
    }
    private void clinical(TreatmentCourse c, String actor) {
        if (c.getContactPractitioner().practitionerId().equals(actor)) return;
        if (c.getAssignments().stream().anyMatch(a -> a.practitioner().practitionerId().equals(actor))) return;
        throw new SecurityException("Assigned clinical practitioner required");
    }
    private void audit(TreatmentCourse c, String actor, String action, String reason) {
        c.audit(actor, action, reason, clock.instant());
    }
    private void refresh(TreatmentCourse c) {
        MedicalHistory h;
        try { h = recordGateway.getHistory(c.getClient().clientId()); }
        catch (RecordUnavailableException unavailable) { h = null; }
        c.replaceHistory(h);
    }
    @Override public synchronized TreatmentCourse createCourse(String id, String clientId, String practitionerId,
                                                               LocalDate start, LocalDate end) {
        if (courses.containsKey(id)) throw new IllegalArgumentException("Duplicate course ID");
        Client client = lookup(clients, clientId, "client");
        Practitioner practitioner = lookup(practitioners, practitionerId, "practitioner");
        if (practitioner.role() != Role.CONTACT_PRACTITIONER) throw new SecurityException("Contact practitioner required");
        TreatmentCourse c = new TreatmentCourse(id, client, practitioner, start, end);
        if (courses.containsKey(c.getCourseId())) throw new IllegalArgumentException("Duplicate course ID");
        refresh(c);
        audit(c, practitionerId, "CREATE", c.getHistory() == null ? "History unavailable" : "Draft created");
        courses.put(c.getCourseId(), c);
        return c;
    }
    public synchronized TreatmentCourse getCourse(String id, String actor) {
        TreatmentCourse c = course(id);
        if (!c.getClient().clientId().equals(actor)) clinical(c, actor);
        return c;
    }
    public synchronized void refreshHistory(String id, String practitioner) {
        TreatmentCourse c = course(id);
        contact(c, practitioner);
        refresh(c);
        audit(c, practitioner, "HISTORY_REFRESH", c.getHistory() == null ? "Unavailable" : "Retrieved");
    }
    public synchronized void reviewHistory(String id, String practitioner, boolean acknowledgeAlert) {
        TreatmentCourse c = course(id);
        contact(c, practitioner);
        c.reviewHistory(practitioner, clock.instant(), acknowledgeAlert);
        audit(c, practitioner, "HISTORY_REVIEW", "Clinical review recorded");
    }
    public synchronized void addService(String id, String practitioner, TreatmentService service) {
        TreatmentCourse c = course(id);
        contact(c, practitioner);
        c.addService(service);
        audit(c, practitioner, "ADD_SERVICE", service.serviceId());
    }
    public synchronized void reviseDraftDuration(String id, String practitioner, LocalDate end) {
        TreatmentCourse c = course(id);
        contact(c, practitioner);
        c.reviseDuration(end);
        audit(c, practitioner, "DRAFT_DURATION", end.toString());
    }
    private CostEstimate estimate(TreatmentCourse c, List<TreatmentService> services, BigDecimal fees) {
        return new CostEstimate(c.getCourseId() + "-EST-" + (c.getEstimates().size() + 1),
                services, fees, billing.calculateEstimate(services, fees), ApprovalStatus.PENDING);
    }
    @Override public synchronized CostEstimate submitEstimate(String id, String practitioner) {
        TreatmentCourse c = course(id);
        contact(c, practitioner);
        CostEstimate e = estimate(c, c.getServices(), c.getRestartFeeTotal());
        c.submitEstimate(e);
        audit(c, practitioner, "SUBMIT_ESTIMATE", e.estimateId());
        return e;
    }
    @Override public synchronized void approveEstimate(String id, String actor, String estimateId) {
        TreatmentCourse c = course(id);
        client(c, actor);
        c.approveEstimate(estimateId);
        audit(c, actor, "ACCEPT_ESTIMATE", "Course activated; " + estimateId);
    }
    @Override public synchronized void rejectEstimate(String id, String actor, String estimateId) {
        TreatmentCourse c = course(id);
        client(c, actor);
        c.rejectEstimate(estimateId);
        audit(c, actor, "REJECT_ESTIMATE", "Course remains draft; " + estimateId);
    }
    public synchronized void assignSpecialist(String id, String actor, String assignmentId,
                                               String specialistId, String specialty) {
        TreatmentCourse c = course(id);
        contact(c, actor);
        c.addAssignment(allocation.assign(assignmentId, lookup(practitioners, specialistId, "specialist"), specialty));
        audit(c, actor, "ASSIGN", specialistId);
    }
    public synchronized void releaseSpecialist(String id, String actor, String assignmentId) {
        TreatmentCourse c = course(id);
        contact(c, actor);
        c.releaseAssignment(assignmentId);
        audit(c, actor, "RELEASE", assignmentId);
    }
    public synchronized void requestChange(String id, String actor, String reason) {
        TreatmentCourse c = course(id);
        client(c, actor);
        OclContracts.require(c.getStatus() == CourseStatus.ACTIVE, "Change request requires active course");
        audit(c, actor, "CLIENT_CHANGE_REQUEST", Money.required(reason, "Reason"));
    }
    @Override public synchronized void updateCourse(String id, String actor, long expectedVersion, CourseChange change) {
        TreatmentCourse c = course(id);
        clinical(c, actor);
        OclContracts.require(c.getVersion() == expectedVersion, "VersionConflict");
        Objects.requireNonNull(change);
        c.proposeChange(change, estimate(c, change.services(), c.getRestartFeeTotal()));
        audit(c, actor, c.getPendingChange() == null ? "APPLY_CHANGE" : "PROPOSE_CHANGE", change.reason());
    }
    @Override public synchronized void decideAmendment(String id, String actor, String estimateId, boolean accept) {
        TreatmentCourse c = course(id);
        client(c, actor);
        c.decideChange(estimateId, accept);
        audit(c, actor, accept ? "ACCEPT_CHANGE" : "REJECT_CHANGE", "Client decision; " + estimateId);
    }
    public synchronized void recordProgress(String id, String actor, String detail) {
        TreatmentCourse c = course(id);
        clinical(c, actor);
        OclContracts.require(c.getStatus() == CourseStatus.ACTIVE, "Progress requires active course");
        audit(c, actor, "PROGRESS", Money.required(detail, "Progress"));
    }
    @Override public synchronized void cancelCourse(String id, String actor, String reason) {
        TreatmentCourse c = course(id);
        if (!c.getClient().clientId().equals(actor)) contact(c, actor);
        String why = Money.required(reason, "Cancellation reason");
        c.cancel();
        audit(c, actor, "CANCEL", why);
    }
    @Override public synchronized void restartCourse(String id, String practitioner, String consentingClient, String eventId) {
        TreatmentCourse c = course(id);
        contact(c, practitioner);
        client(c, consentingClient);
        c.restart(new RestartFee(eventId, restartFee), c.getCourseId() + "-EST-" + (c.getEstimates().size() + 1));
        audit(c, practitioner, "RESTART", "Fee accepted by " + consentingClient + "; event " + eventId);
    }
    @Override public synchronized void completeCourse(String id, String actor, BigDecimal cost, LocalDate date) {
        TreatmentCourse c = course(id);
        contact(c, actor);
        c.complete(cost, date);
        audit(c, actor, "COMPLETE", "Final cost and completion date recorded");
    }
    @Override public synchronized List<TreatmentCourseSummary> listCourses(String managerId, CourseStatus filter) {
        if (lookup(practitioners, managerId, "staff").role() != Role.SITE_MANAGER)
            throw new SecurityException("Site manager required");
        return courses.values().stream().filter(c -> filter == null || c.getStatus() == filter)
                .map(c -> new TreatmentCourseSummary(c.getCourseId(), c.getStatus(), c.getExpectedEnd(),
                        c.getActualEnd(), c.getFinalCost(), c.getVersion())).toList();
    }
    private void ensurePaymentAllowed(TreatmentCourse c, String paymentId) {
        OclContracts.require(c.getStatus() == CourseStatus.ACTIVE || c.getStatus() == CourseStatus.COMPLETED,
                "Settlement requires agreed course");
        OclContracts.require(c.getPendingChange() == null, "Decide pending amendment first");
        Money.required(paymentId, "Payment ID");
        OclContracts.require(c.getPayments().stream().noneMatch(p -> p.paymentId().equals(paymentId.trim())), "Duplicate payment ID");
    }
    private List<PaymentRecord> paymentsFor(TreatmentCourse c, String serviceId) {
        return c.getPayments().stream().filter(p -> p.serviceId().equals(serviceId)).toList();
    }
    public synchronized PaymentRecord settleService(String id, String actor, String serviceId,
                                                    String paymentId, String policyId, boolean surchargeAccepted) {
        TreatmentCourse c = course(id);
        client(c, actor);
        ensurePaymentAllowed(c, paymentId);
        OclContracts.require(paymentsFor(c, serviceId).isEmpty(), "Service already has initial settlement");
        TreatmentService service = c.getServices().stream().filter(s -> s.serviceId().equals(serviceId))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown service"));
        SettlementMethod method = new ClientSettlement();
        if (policyId != null) {
            InsurancePolicy policy = insurance.getPolicy(policyId);
            if (!policy.clientId().equals(actor)) throw new SecurityException("Policy belongs to another client");
            OclContracts.require(policy.surchargeRate().signum() == 0 || surchargeAccepted, "Insurance surcharge consent required");
            method = new InsuranceSettlement(insurance, service.serviceType());
        }
        PaymentResult result = billing.createCharge(service, method).settle(id, policyId);
        PaymentRecord record = new PaymentRecord(paymentId, serviceId, policyId == null ? "CLIENT" : "INSURANCE", result);
        c.recordSettlement(record);
        audit(c, actor, "SETTLEMENT", serviceId);
        return record;
    }
    public synchronized PaymentRecord settleOutstanding(String id, String actor, String serviceId, String paymentId) {
        TreatmentCourse c = course(id);
        client(c, actor);
        ensurePaymentAllowed(c, paymentId);
        List<PaymentRecord> records = paymentsFor(c, serviceId);
        OclContracts.require(!records.isEmpty(), "Initial settlement required");
        BigDecimal balance = records.get(records.size() - 1).result().balance();
        OclContracts.require(balance.signum() > 0, "No outstanding balance");
        PaymentRecord record = new PaymentRecord(paymentId, serviceId, "CLIENT_BALANCE",
                new ClientSettlement().settle(balance, id, null));
        c.recordSettlement(record);
        audit(c, actor, "BALANCE_SETTLEMENT", serviceId);
        return record;
    }
    public synchronized PaymentRecord settleRestartFee(String id, String actor, String eventId, String paymentId) {
        TreatmentCourse c = course(id);
        client(c, actor);
        ensurePaymentAllowed(c, paymentId);
        RestartFee fee = c.getRestartFees().stream().filter(f -> f.eventId().equals(eventId))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown restart event"));
        String chargeId = "RESTART:" + eventId;
        OclContracts.require(paymentsFor(c, chargeId).isEmpty(), "Restart fee already settled");
        PaymentRecord record = new PaymentRecord(paymentId, chargeId, "CLIENT",
                new ClientSettlement().settle(fee.amount(), id, null));
        c.recordSettlement(record);
        audit(c, actor, "RESTART_FEE_SETTLEMENT", eventId);
        return record;
    }
}
