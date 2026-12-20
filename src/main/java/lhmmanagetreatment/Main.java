package lhmmanagetreatment;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

public final class Main {
    private Main() { }
    private static BigDecimal money(String value) { return new BigDecimal(value); }

    public static void main(String[] args) {
        InMemoryMedicalRecordGateway records = new InMemoryMedicalRecordGateway();
        records.put("C001", new MedicalHistory("MH001", List.of("Recorded allergy alert")));
        TreatmentManager manager = new TreatmentManager(records, new BillingService(), new AllocationService(),
                new InsuranceAdapter(), Clock.systemUTC(), money("35.00"));
        manager.registerClient(new Client("C001", "Sample Client", "client@example.invalid"));
        manager.registerPractitioner(new Practitioner("P001", "Contact Practitioner", "General", Role.CONTACT_PRACTITIONER));
        manager.registerPractitioner(new Practitioner("P002", "Consultant", "Cardiology", Role.CONSULTANT));
        manager.registerPractitioner(new Practitioner("M001", "Site Manager", "Administration", Role.SITE_MANAGER));
        manager.registerPolicy(new InsurancePolicy("POL001", "C001", money("0.70"), money("0.05"), true));
        LocalDate start = LocalDate.of(2026, 12, 10);
        LocalDate end = LocalDate.of(2026, 12, 24);
        TreatmentCourse c = manager.createCourse("TC001", "C001", "P001", start, end);
        System.out.println("LHM | Manage Treatment Course (UC-TC-01)");
        System.out.println("1. Course created: " + c.getCourseId() + " [" + c.getStatus() + "]");
        System.out.println("2. Medical history available; allergy alert: " + c.getHistory().hasAlert());
        manager.reviewHistory("TC001", "P001", true);
        System.out.println("   Practitioner review recorded: " + c.isHistoryReviewed());

        TreatmentService consultation = TreatmentService.consultation("S001", money("100"));
        TreatmentService procedure = TreatmentService.procedure("S002", money("120"), money("30"));
        manager.addService("TC001", "P001", consultation);
        CostEstimate e = manager.submitEstimate("TC001", "P001");
        System.out.println("3. Itemised estimate: GBP " + e.total() + " [" + e.approval() + "]");
        manager.rejectEstimate("TC001", "C001", e.estimateId());
        System.out.println("4. First estimate rejected: " + c.getStatus());
        CostEstimate revised = manager.submitEstimate("TC001", "P001");
        manager.approveEstimate("TC001", "C001", revised.estimateId());
        System.out.println("5. Revised estimate accepted: " + c.getStatus());
        manager.assignSpecialist("TC001", "P001", "A001", "P002", "Cardiology");
        System.out.println("6. Specialist assigned: " + c.getAssignments().get(0).assignedRole());

        CourseChange change = new CourseChange(List.of(consultation, procedure), end.plusDays(3), "Additional agreed service");
        manager.updateCourse("TC001", "P001", c.getVersion(), change);
        System.out.println("7. Proposed amendment; current agreed total: GBP " + c.getAgreedEstimate().total());
        System.out.println("   Proposed total: GBP " + c.latestEstimate().total());
        manager.decideAmendment("TC001", "C001", c.latestEstimate().estimateId(), false);
        System.out.println("   Rejected; unchanged agreed total: GBP " + c.getAgreedEstimate().total());
        manager.updateCourse("TC001", "P001", c.getVersion(), change);
        manager.decideAmendment("TC001", "C001", c.latestEstimate().estimateId(), true);
        System.out.println("   Accepted; revised total: GBP " + c.getAgreedEstimate().total());
        manager.recordProgress("TC001", "P002", "Progress recorded by consultant");

        PaymentRecord clientPayment = manager.settleService("TC001", "C001", "S001", "PAY001", null, false);
        PaymentRecord insurancePayment = manager.settleService("TC001", "C001", "S002", "PAY002", "POL001", true);
        System.out.println("8. Bridge client settlement: GBP " + clientPayment.amountSettled() + " [" + clientPayment.status() + "]");
        System.out.println("   Bridge insurance settlement: due GBP " + insurancePayment.result().amountDue()
                + ", covered GBP " + insurancePayment.amountSettled() + ", balance GBP " + insurancePayment.result().balance());
        manager.settleOutstanding("TC001", "C001", "S002", "PAY003");

        manager.cancelCourse("TC001", "C001", "Client requested pause");
        System.out.println("9. Cancellation: " + c.getStatus());
        manager.restartCourse("TC001", "P001", "C001", "RESTART001");
        System.out.println("10. Restart: " + c.getStatus() + ", additional fee GBP " + c.getRestartFeeTotal());
        manager.settleRestartFee("TC001", "C001", "RESTART001", "PAY004");
        manager.completeCourse("TC001", "P001", c.getAgreedEstimate().total(), end.plusDays(3));
        System.out.println("11. Completed: " + c.getStatus() + ", final cost GBP " + c.getFinalCost()
                + ", actual end " + c.getActualEnd());
        System.out.println("12. Management summary: " + manager.listCourses("M001", CourseStatus.COMPLETED));
        System.out.println("Estimate revisions: " + c.getEstimates().size() + "; audit entries: " + c.getAudit().size());
    }
}
