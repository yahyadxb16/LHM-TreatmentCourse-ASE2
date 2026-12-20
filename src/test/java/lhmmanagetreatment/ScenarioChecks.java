package lhmmanagetreatment;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

public final class ScenarioChecks {
    private static final LocalDate START = LocalDate.of(2026, 12, 10);
    private static final LocalDate END = START.plusDays(14);
    private static final String C = "C01", P = "P01", S = "S01", ID = "TC01";
    private static String displayedEstimateId(TreatmentCourse c) {
        return c.latestEstimate() == null ? null : c.latestEstimate().estimateId();
    }
    private static BigDecimal money(String s) { return new BigDecimal(s); }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static void eq(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual))
            throw new AssertionError("Expected " + expected + ", actual " + actual);
    }
    private static void amount(String expected, BigDecimal actual) {
        check(actual != null && money(expected).compareTo(actual) == 0, "Expected " + expected + ", actual " + actual);
    }
    private static void fails(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable failure) {
            if (!type.isInstance(failure)) throw new AssertionError("Expected " + type.getSimpleName() + ", got " + failure, failure);
            return;
        }
        throw new AssertionError("Expected " + type.getSimpleName());
    }
    private static final class Fixture {
        final InMemoryMedicalRecordGateway history = new InMemoryMedicalRecordGateway();
        final TreatmentManager manager = new TreatmentManager(history, new BillingService(), new AllocationService(),
                new InsuranceAdapter(), Clock.fixed(Instant.parse("2026-12-20T10:00:00Z"), ZoneOffset.UTC), money("35"));
        Fixture() {
            manager.registerClient(new Client(C, "Demo Client", "demo@example.invalid"));
            manager.registerClient(new Client("C02", "Second Client", "second@example.invalid"));
            manager.registerPractitioner(new Practitioner(P, "Contact Practitioner", "General", Role.CONTACT_PRACTITIONER));
            manager.registerPractitioner(new Practitioner(S, "Specialist", "Cardiology", Role.CONSULTANT));
            manager.registerPractitioner(new Practitioner("P02", "Other Practitioner", "General", Role.CONTACT_PRACTITIONER));
            manager.registerPractitioner(new Practitioner("M01", "Site Manager", "Administration", Role.SITE_MANAGER));
            history.put(C, new MedicalHistory("H01", List.of("Recorded allergy")));
            manager.registerPolicy(new InsurancePolicy("INS01", C, money("0.70"), money("0.05"), true));
            manager.registerPolicy(new InsurancePolicy("INS02", "C02", money("0.80"), money("0"), true));
            manager.registerPolicy(new InsurancePolicy("INS03", C, money("0.80"), money("0"), false));
        }
        TreatmentCourse draft() { return manager.createCourse(ID, C, P, START, END); }
        TreatmentCourse pending() {
            TreatmentCourse c = draft();
            manager.reviewHistory(ID, P, true);
            manager.addService(ID, P, consultation());
            manager.submitEstimate(ID, P);
            return c;
        }
        TreatmentCourse active() {
            TreatmentCourse c = pending(); manager.approveEstimate(ID, C, displayedEstimateId(c)); return c;
        }
        TreatmentService consultation() { return TreatmentService.consultation("SV1", money("100")); }
        TreatmentService procedure() { return TreatmentService.procedure("SV2", money("120"), money("30")); }
        CourseChange increased(TreatmentCourse c) {
            return new CourseChange(List.of(consultation(), procedure()), c.getExpectedEnd().plusDays(3), "Further treatment");
        }
    }

    static void newCourseIsDraft() {
        Fixture f=new Fixture(); TreatmentCourse c=f.draft();
        eq(CourseStatus.DRAFT,c.getStatus()); eq(C,c.getClient().clientId()); check(c.getHistory()!=null,"History retrieved");
    }

    static void creationRequiresRegisteredClient() {
        Fixture f=new Fixture(); fails(IllegalArgumentException.class,()->f.manager.createCourse(ID,"MISSING",P,START,END));
    }

    static void creationRequiresContactPractitioner() {
        Fixture f=new Fixture(); fails(SecurityException.class,()->f.manager.createCourse(ID,C,S,START,END));
    }

    static void duplicateCourseIdRejected() {
        Fixture f=new Fixture(); f.draft(); fails(IllegalArgumentException.class,()->f.manager.createCourse(ID,C,P,START,END));
    }

    static void invalidDateRangeRejected() {
        Fixture f=new Fixture(); fails(IllegalArgumentException.class,()->f.manager.createCourse(ID,C,P,START,START.minusDays(1)));
    }

    static void emptyServiceEstimateRejected() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.draft();
        fails(IllegalStateException.class,()->f.manager.submitEstimate(ID,P));
        eq(0,c.getEstimates().size());
    }

    static void negativeServiceFeeRejected() {
        fails(IllegalArgumentException.class,()->TreatmentService.consultation("SV1",money("-1")));
    }

    static void duplicateServiceIdRejected() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.draft();
        f.manager.addService(ID,P,f.consultation());
        fails(IllegalArgumentException.class,()->f.manager.addService(ID,P,f.consultation()));
        eq(1,c.getServices().size());
    }

    static void allergyRequiresAcknowledgement() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.draft();
        fails(IllegalStateException.class,()->f.manager.reviewHistory(ID,P,false));
        check(!c.isHistoryReviewed(),"Review not silently recorded");
    }

    static void outageBlocksActivation() {
        Fixture f=new Fixture();
        f.history.setAvailable(false);
        TreatmentCourse c=f.draft();
        eq(null,c.getHistory());
        f.manager.addService(ID,P,f.consultation());
        f.manager.submitEstimate(ID,P);
        fails(IllegalStateException.class,()->f.manager.approveEstimate(ID, C, displayedEstimateId(c)));
        eq(CourseStatus.DRAFT,c.getStatus());
        eq(ApprovalStatus.PENDING,c.latestEstimate().approval());
    }

    static void recoveredHistoryEnablesActivation() {
        Fixture f=new Fixture();
        f.history.setAvailable(false);
        TreatmentCourse c=f.draft();
        f.history.setAvailable(true);
        f.manager.refreshHistory(ID,P);
        f.manager.reviewHistory(ID,P,true);
        f.manager.addService(ID,P,f.consultation());
        f.manager.submitEstimate(ID,P);
        f.manager.approveEstimate(ID, C, displayedEstimateId(c));
        eq(CourseStatus.ACTIVE,c.getStatus());
    }

    static void draftCannotActivateWithoutReview() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.draft();
        f.manager.addService(ID,P,f.consultation());
        f.manager.submitEstimate(ID,P);
        fails(IllegalStateException.class,()->f.manager.approveEstimate(ID, C, displayedEstimateId(c)));
        eq(CourseStatus.DRAFT,c.getStatus());
    }

    static void draftCannotActivateWithoutEstimate() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.draft();
        f.manager.reviewHistory(ID,P,true);
        f.manager.addService(ID,P,f.consultation());
        fails(IllegalStateException.class,()->f.manager.approveEstimate(ID, C, displayedEstimateId(c)));
        eq(CourseStatus.DRAFT,c.getStatus());
    }

    static void validApprovalActivatesCourse() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        eq(CourseStatus.ACTIVE,c.getStatus());
        eq(ApprovalStatus.ACCEPTED,c.getAgreedEstimate().approval());
        amount("100",c.getAgreedEstimate().total());
    }

    static void declineLeavesDraftAndRetainsEstimate() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.pending();
        f.manager.rejectEstimate(ID, C, displayedEstimateId(c));
        eq(CourseStatus.DRAFT,c.getStatus());
        eq(ApprovalStatus.REJECTED,c.latestEstimate().approval());
        f.manager.submitEstimate(ID,P);
        eq(2,c.getEstimates().size());
        eq(ApprovalStatus.REJECTED,c.getEstimates().get(0).approval());
    }

    static void wrongClientCannotApprove() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.pending();
        fails(SecurityException.class,()->f.manager.approveEstimate(ID, "C02", displayedEstimateId(c)));
        eq(ApprovalStatus.PENDING,c.latestEstimate().approval());
    }

    static void draftEditInvalidatesPendingEstimate() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.pending();
        f.manager.addService(ID,P,f.procedure());
        eq(ApprovalStatus.REJECTED,c.latestEstimate().approval());
        fails(IllegalStateException.class,()->f.manager.approveEstimate(ID, C, displayedEstimateId(c)));
        amount("250",f.manager.submitEstimate(ID,P).total());
    }

    static void itemisedEstimateIncludesProceduresAndVaccinations() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.draft();
        f.manager.addService(ID,P,f.consultation());
        f.manager.addService(ID,P,f.procedure());
        f.manager.addService(ID,P,TreatmentService.vaccination("SV3",money("20"),2));
        amount("290",f.manager.submitEstimate(ID,P).total());
    }

    static void duplicateAssignmentRejected() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.assignSpecialist(ID,P,"A1",S,"Cardiology");
        fails(IllegalStateException.class,()->f.manager.assignSpecialist(ID,P,"A2",S,"Cardiology"));
        eq(1,c.getAssignments().size());
    }

    static void specialtyMismatchRejected() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        fails(IllegalArgumentException.class,()->f.manager.assignSpecialist(ID,P,"A1",S,"Neurology"));
        eq(0,c.getAssignments().size());
    }

    static void assignedSpecialistCanRecordProgress() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.assignSpecialist(ID,P,"A1",S,"Cardiology");
        f.manager.recordProgress(ID,S,"Reviewed progress");
        eq("PROGRESS",c.getAudit().get(c.getAudit().size()-1).action());
        f.manager.releaseSpecialist(ID,P,"A1");
        fails(SecurityException.class,()->f.manager.recordProgress(ID,S,"Not assigned"));
    }

    static void unauthorisedChangeRejected() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        fails(SecurityException.class,()->f.manager.updateCourse(ID,"P02",c.getVersion(),f.increased(c)));
        eq(null,c.getPendingChange());
    }

    static void clientMayRequestButNotApplyChange() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.requestChange(ID,C,"Request longer duration");
        eq("CLIENT_CHANGE_REQUEST",c.getAudit().get(c.getAudit().size()-1).action());
        fails(SecurityException.class,()->f.manager.updateCourse(ID,C,c.getVersion(),f.increased(c)));
    }

    static void unchangedCostAmendmentApplies() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.updateCourse(ID,P,c.getVersion(),new CourseChange(c.getServices(),END.plusDays(5),"Extend"));
        eq(END.plusDays(5),c.getExpectedEnd());
        eq(null,c.getPendingChange());
        amount("100",c.getAgreedEstimate().total());
    }

    static void changedCostWaitsForAgreement() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.updateCourse(ID,P,c.getVersion(),f.increased(c));
        eq(1,c.getServices().size());
        eq(END,c.getExpectedEnd());
        amount("100",c.getAgreedEstimate().total());
        amount("250",c.latestEstimate().total());
        check(c.getPendingChange()!=null,"Pending amendment");
    }

    static void rejectedChangeLeavesAgreedPlan() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.updateCourse(ID,P,c.getVersion(),f.increased(c));
        f.manager.decideAmendment(ID, C, displayedEstimateId(c), false);
        eq(1,c.getServices().size());
        eq(END,c.getExpectedEnd());
        amount("100",c.getAgreedEstimate().total());
        eq(ApprovalStatus.REJECTED,c.latestEstimate().approval());
    }

    static void acceptedChangeAppliesNewPlan() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.updateCourse(ID,P,c.getVersion(),f.increased(c));
        f.manager.decideAmendment(ID, C, displayedEstimateId(c), true);
        eq(2,c.getServices().size());
        eq(END.plusDays(3),c.getExpectedEnd());
        amount("250",c.getAgreedEstimate().total());
    }

    static void blankReasonRejected() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        fails(IllegalArgumentException.class,()->new CourseChange(c.getServices(),END.plusDays(1)," "));
    }

    static void noOpAmendmentRejected() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        fails(IllegalStateException.class,()->f.manager.updateCourse(ID,P,c.getVersion(),new CourseChange(c.getServices(),END,"No change")));
    }

    static void staleVersionRejected() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        long old=c.getVersion();
        f.manager.recordProgress(ID,P,"Progress");
        fails(IllegalStateException.class,()->f.manager.updateCourse(ID,P,old,f.increased(c)));
    }

    static void competingWritesOneWinner() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        long version=c.getVersion();
        AtomicInteger won=new AtomicInteger(), conflicts=new AtomicInteger();
        CountDownLatch start=new CountDownLatch(1);
        Runnable task=()->{try { start.await();
        f.manager.updateCourse(ID,P,version,new CourseChange(c.getServices(),END.plusDays(1),"Concurrent update"));
        won.incrementAndGet();
        } catch(IllegalStateException e){conflicts.incrementAndGet();} catch(InterruptedException e){Thread.currentThread().interrupt();}};
        Thread a=new Thread(task), b=new Thread(task);
        a.start();
        b.start();
        start.countDown();
        try {a.join(3000);
        b.join(3000);} catch(InterruptedException e){throw new AssertionError(e);} check(!a.isAlive()&&!b.isAlive(),"Threads finished");
        eq(1,won.get());
        eq(1,conflicts.get());
    }

    static void draftCannotCancel() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.draft();
        fails(IllegalStateException.class,()->f.manager.cancelCourse(ID,C,"Reason"));
        eq(CourseStatus.DRAFT,c.getStatus());
    }

    static void cancelKeepsHistoryAndRejectedPendingAmendment() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.updateCourse(ID,P,c.getVersion(),f.increased(c));
        f.manager.cancelCourse(ID,C,"Client request");
        eq(CourseStatus.CANCELLED,c.getStatus());
        eq(null,c.getPendingChange());
        eq(ApprovalStatus.REJECTED,c.latestEstimate().approval());
        amount("100",c.getAgreedEstimate().total());
    }

    static void activeCannotRestart() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        fails(IllegalStateException.class,()->f.manager.restartCourse(ID,P,C,"R1"));
        eq(0,c.getRestartFees().size());
    }

    static void restartFeeChargedOncePerEvent() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.cancelCourse(ID,C,"Stop");
        f.manager.restartCourse(ID,P,C,"R1");
        eq(CourseStatus.ACTIVE,c.getStatus());
        amount("135",c.getAgreedEstimate().total());
        fails(IllegalStateException.class,()->f.manager.restartCourse(ID,P,C,"R1"));
        f.manager.cancelCourse(ID,C,"Stop again");
        fails(IllegalStateException.class,()->f.manager.restartCourse(ID,P,C,"R1"));
        eq(1,c.getRestartFees().size());
        f.manager.restartCourse(ID,P,C,"R2");
        amount("170",c.getAgreedEstimate().total());
        eq(2,c.getRestartFees().size());
    }

    static void restartRequiresRightClient() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.cancelCourse(ID,C,"Stop");
        fails(SecurityException.class,()->f.manager.restartCourse(ID,P,"C02","R1"));
        eq(CourseStatus.CANCELLED,c.getStatus());
    }

    static void completeStoresFinalCostAndDate() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.completeCourse(ID,P,money("125"),END);
        eq(CourseStatus.COMPLETED,c.getStatus());
        amount("125",c.getFinalCost());
        eq(END,c.getActualEnd());
        fails(IllegalStateException.class,()->f.manager.cancelCourse(ID,C,"Stop"));
    }

    static void completionRejectsNegativeCostAndEarlyDate() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        fails(IllegalArgumentException.class,()->f.manager.completeCourse(ID,P,money("-1"),END));
        fails(IllegalArgumentException.class,()->f.manager.completeCourse(ID,P,money("100"),START.minusDays(1)));
        eq(CourseStatus.ACTIVE,c.getStatus());
        eq(null,c.getFinalCost());
    }

    static void pendingAmendmentBlocksCompletion() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.updateCourse(ID,P,c.getVersion(),f.increased(c));
        fails(IllegalStateException.class,()->f.manager.completeCourse(ID,P,money("250"),END));
    }

    static void bridgeAllChargeTypesClientAndInsurance() {
        InsuranceAdapter adapter=new InsuranceAdapter();
        adapter.register(new InsurancePolicy("POL",C,money("0.50"),money("0.10"),true));
        BillingService b=new BillingService();
        Fixture f=new Fixture();
        List<TreatmentService> items=List.of(f.consultation(),f.procedure(),TreatmentService.vaccination("SV3",money("20"),2));
        String[] prices={"100","150","40"};
        for(int i=0;i<items.size();i++){ TreatmentCharge direct=b.createCharge(items.get(i),new ClientSettlement());
        TreatmentCharge insured=b.createCharge(items.get(i),new InsuranceSettlement(adapter, items.get(i).serviceType()));
        amount(prices[i],direct.calculateAmount());
        eq(direct.calculateAmount(),insured.calculateAmount());
        eq(PaymentStatus.SETTLED,direct.settle(ID,null).status());
        eq(PaymentStatus.PART_SETTLED,insured.settle(ID,"POL").status());
        }
    }

    static void insuranceCalculatesBalanceAndSurcharge() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        PaymentRecord payment=f.manager.settleService(ID,C,"SV1","PAY1","INS01",true);
        amount("105",payment.result().amountDue());
        amount("70",payment.amountSettled());
        amount("35",payment.result().balance());
        eq(PaymentStatus.PART_SETTLED,payment.status());
        PaymentRecord balance=f.manager.settleOutstanding(ID,C,"SV1","PAY2");
        amount("35",balance.amountSettled());
        eq(PaymentStatus.SETTLED,balance.status());
        fails(IllegalStateException.class,()->f.manager.settleOutstanding(ID,C,"SV1","PAY3"));
        eq(2,c.getPayments().size());
    }

    static void policyOwnershipAndActiveChecked() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        fails(SecurityException.class,()->f.manager.settleService(ID,C,"SV1","PAY1","INS02",true));
        fails(IllegalStateException.class,()->f.manager.settleService(ID,C,"SV1","PAY1","INS03",true));
        eq(0,c.getPayments().size());
    }

    static void insuranceSurchargeRequiresConsent() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        fails(IllegalStateException.class,()->f.manager.settleService(ID,C,"SV1","PAY1","INS01",false));
        eq(0,c.getPayments().size());
    }

    static void duplicateSettlementRejected() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.settleService(ID,C,"SV1","PAY1",null,false);
        fails(IllegalStateException.class,()->f.manager.settleService(ID,C,"SV1","PAY2",null,false));
        eq(1,c.getPayments().size());
    }

    static void billedServiceCannotBeRepriced() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.settleService(ID,C,"SV1","PAY1",null,false);
        fails(IllegalStateException.class,()->f.manager.updateCourse(ID,P,c.getVersion(),new CourseChange(List.of(f.consultation().updateFee(money("150"))),END,"Reprice")));
        amount("100",c.getAgreedEstimate().total());
    }

    static void restartFeeCanBeSettledSeparately() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        f.manager.cancelCourse(ID,C,"Stop");
        f.manager.restartCourse(ID,P,C,"R1");
        PaymentRecord r=f.manager.settleRestartFee(ID,C,"R1","RF1");
        amount("35",r.amountSettled());
        eq("RESTART:R1",r.serviceId());
        fails(IllegalStateException.class,()->f.manager.settleRestartFee(ID,C,"R1","RF2"));
    }

    static void managementListingRestrictedAndFiltered() {
        Fixture f=new Fixture();
        f.active();
        eq(1,f.manager.listCourses("M01",CourseStatus.ACTIVE).size());
        eq(0,f.manager.listCourses("M01",CourseStatus.CANCELLED).size());
        fails(SecurityException.class,()->f.manager.listCourses(P,null));
    }

    static void collectionsCannotBeModifiedExternally() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        fails(UnsupportedOperationException.class,()->c.getServices().clear());
        fails(UnsupportedOperationException.class,()->c.getEstimates().clear());
        eq(1,c.getServices().size());
    }

    static void noReadForUnassignedPractitioner() {
        Fixture f=new Fixture(); f.active(); fails(SecurityException.class,()->f.manager.getCourse(ID,"P02"));
    }

    static void auditRecordsActorTimeAndVersion() {
        Fixture f=new Fixture();
        TreatmentCourse c=f.active();
        AuditEntry e=c.getAudit().get(c.getAudit().size()-1);
        eq(C,e.actorId());
        eq("ACCEPT_ESTIMATE",e.action());
        eq(c.getVersion(),e.version());
        eq(Instant.parse("2026-12-20T10:00:00Z"),e.timestamp());
    }

    static void duplicatePaymentIdAcrossServicesRejected() {
        Fixture f = new Fixture();
        TreatmentCourse c = f.active();
        f.manager.updateCourse(ID,P,c.getVersion(),f.increased(c));
        f.manager.decideAmendment(ID, C, displayedEstimateId(c), true);
        f.manager.settleService(ID,C,"SV1","PAY1",null,false);
        fails(IllegalStateException.class,()->f.manager.settleService(ID,C,"SV2","PAY1",null,false));
        eq(1,c.getPayments().size());
    }

    static void pendingAmendmentBlocksSettlement() {
        Fixture f = new Fixture();
        TreatmentCourse c = f.active();
        f.manager.updateCourse(ID,P,c.getVersion(),f.increased(c));
        fails(IllegalStateException.class,()->f.manager.settleService(ID,C,"SV1","PAY1",null,false));
        eq(0,c.getPayments().size());
    }

    static void paymentCannotExceedDue() {
        fails(IllegalArgumentException.class,()->new PaymentResult(money("100"),money("101")));
    }

    static void policyRateOutsideUnitIntervalRejected() {
        fails(IllegalArgumentException.class,()->new InsurancePolicy("POL",C,money("1.2"),money("0"),true));
    }

    static void amendmentCannotRemoveAllServices() {
        Fixture f = new Fixture();
        TreatmentCourse c = f.active();
        fails(IllegalStateException.class,()->f.manager.updateCourse(ID,P,c.getVersion(),new CourseChange(List.of(),END,"Remove")));
        eq(1,c.getServices().size());
    }

    static void reviewResetsOnHistoryRefresh() {
        Fixture f = new Fixture();
        TreatmentCourse c = f.pending();
        f.history.setAvailable(false);
        f.manager.refreshHistory(ID,P);
        check(!c.isHistoryReviewed(),"Review invalidated");
        fails(IllegalStateException.class,()->f.manager.approveEstimate(ID, C, displayedEstimateId(c)));
        eq(CourseStatus.DRAFT,c.getStatus());
    }

    static void noPaymentForDraftCourse() {
        Fixture f = new Fixture();
        TreatmentCourse c = f.pending();
        fails(IllegalStateException.class,()->f.manager.settleService(ID,C,"SV1","PAY1",null,false));
        eq(0,c.getPayments().size());
    }

    static void completionRejectsDraft() {
        Fixture f = new Fixture();
        TreatmentCourse c = f.draft();
        fails(IllegalStateException.class,()->f.manager.completeCourse(ID,P,money("100"),END));
        eq(null,c.getFinalCost());
    }

    static void completionRejectsFractionOfPenny() {
        Fixture f = new Fixture();
        TreatmentCourse c = f.active();
        fails(IllegalArgumentException.class, () -> f.manager.completeCourse(ID, P, money("100.001"), END));
        eq(CourseStatus.ACTIVE, c.getStatus());
        eq(null, c.getFinalCost());
    }

    static void staleDraftApprovalRejected() {
        Fixture f = new Fixture();
        TreatmentCourse c = f.pending();
        String oldId = displayedEstimateId(c);
        f.manager.addService(ID, P, f.procedure());
        String newId = f.manager.submitEstimate(ID, P).estimateId();
        fails(IllegalStateException.class, () -> f.manager.approveEstimate(ID, C, oldId));
        eq(CourseStatus.DRAFT, c.getStatus());
        eq(ApprovalStatus.PENDING, c.latestEstimate().approval());
        f.manager.approveEstimate(ID, C, newId);
        eq(CourseStatus.ACTIVE, c.getStatus());
        amount("250", c.getAgreedEstimate().total());
    }

    static void staleDraftRejectionCannotRejectNewEstimate() {
        Fixture f = new Fixture();
        TreatmentCourse c = f.pending();
        String oldId = displayedEstimateId(c);
        String newId = f.manager.submitEstimate(ID, P).estimateId();
        fails(IllegalStateException.class, () -> f.manager.rejectEstimate(ID, C, oldId));
        eq(ApprovalStatus.PENDING, c.latestEstimate().approval());
        f.manager.rejectEstimate(ID, C, newId);
        eq(ApprovalStatus.REJECTED, c.latestEstimate().approval());
    }

    static void staleAmendmentDecisionCannotAcceptNewProposal() {
        Fixture f = new Fixture();
        TreatmentCourse c = f.active();
        f.manager.updateCourse(ID, P, c.getVersion(), f.increased(c));
        String oldId = displayedEstimateId(c);
        f.manager.decideAmendment(ID, C, oldId, false);
        f.manager.updateCourse(ID, P, c.getVersion(), new CourseChange(
                List.of(f.consultation(), f.procedure(), TreatmentService.vaccination("SV3", money("20"), 2)),
                END.plusDays(5), "New proposal"));
        String newId = displayedEstimateId(c);
        fails(IllegalStateException.class, () -> f.manager.decideAmendment(ID, C, oldId, true));
        amount("100", c.getAgreedEstimate().total());
        eq(ApprovalStatus.PENDING, c.latestEstimate().approval());
        f.manager.decideAmendment(ID, C, newId, true);
        amount("290", c.getAgreedEstimate().total());
    }

    static void bridgePricesMatchEstimateForAllServices() {
        BillingService billing = new BillingService();
        Fixture f = new Fixture();
        List<TreatmentService> services = List.of(f.consultation(), f.procedure(),
                TreatmentService.vaccination("SV3", money("20"), 2));
        for (TreatmentService service : services) {
            eq(service.agreedFee(), billing.createCharge(service, new ClientSettlement()).calculateAmount());
        }
        amount("290", billing.calculateEstimate(services, money("0")));
    }

    static void enteredFeesRequireWholePennies() {
        fails(IllegalArgumentException.class, () ->
                TreatmentService.consultation("SV1", money("100.001")));
        fails(IllegalArgumentException.class, () ->
                new RestartFee("R1", money("35.001")));
    }

    static void derivedInsuranceAmountsRoundToPennies() {
        InsuranceAdapter adapter = new InsuranceAdapter();
        adapter.register(new InsurancePolicy("POL", C, money("0.3333"), money("0.025"), true));
        CoverageDecision result = adapter.assessCoverage("POL", ServiceType.PROCEDURE, money("99.99"));
        amount("102.49", result.amountDue());
        amount("33.33", result.coveredAmount());
        amount("69.16", result.outstanding());
    }

    static void coverageDecisionContainsServiceType() {
        InsuranceAdapter adapter = new InsuranceAdapter();
        adapter.register(new InsurancePolicy("POL", C, money("0.70"), money("0.05"), true));
        CoverageDecision decision = adapter.assessCoverage("POL", ServiceType.VACCINATION, money("100"));
        eq(ServiceType.VACCINATION, decision.serviceType());
        eq("POL", decision.policyId());
        amount("100", decision.serviceAmount());
        amount("70", decision.coveredAmount());
        amount("5", decision.surcharge());
        amount("35", decision.outstanding());
    }

    static void insuranceSettlementPassesServiceTypeToAdapter() {
        IInsuranceService service = (policy, type, charge) -> {
            eq(ServiceType.PROCEDURE, type);
            return new CoverageDecision(policy, type, charge, money("90"), money("10"));
        };
        TreatmentCharge charge = new ProcedureCharge(money("120"), money("30"),
                new InsuranceSettlement(service, ServiceType.PROCEDURE));
        PaymentResult result = charge.settle(ID, "POL");
        amount("160", result.amountDue());
        amount("90", result.amountSettled());
    }

    static void insuranceRejectsMismatchedCoverageDecision() {
        IInsuranceService service = (policy, type, charge) ->
                new CoverageDecision(policy, ServiceType.CONSULTATION, charge, money("50"), money("0"));
        SettlementMethod settlement = new InsuranceSettlement(service, ServiceType.PROCEDURE);
        fails(IllegalStateException.class, () -> settlement.settle(money("100"), ID, "POL"));
    }

    public static void main(String[] args) {
        List<String> failures=new ArrayList<>();
        int passed=0;
        try { newCourseIsDraft(); passed++; System.out.println("PASS newCourseIsDraft"); } catch (Throwable e) { failures.add("newCourseIsDraft: "+e); }
        try { creationRequiresRegisteredClient(); passed++; System.out.println("PASS creationRequiresRegisteredClient"); } catch (Throwable e) { failures.add("creationRequiresRegisteredClient: "+e); }
        try { creationRequiresContactPractitioner(); passed++; System.out.println("PASS creationRequiresContactPractitioner"); } catch (Throwable e) { failures.add("creationRequiresContactPractitioner: "+e); }
        try { duplicateCourseIdRejected(); passed++; System.out.println("PASS duplicateCourseIdRejected"); } catch (Throwable e) { failures.add("duplicateCourseIdRejected: "+e); }
        try { invalidDateRangeRejected(); passed++; System.out.println("PASS invalidDateRangeRejected"); } catch (Throwable e) { failures.add("invalidDateRangeRejected: "+e); }
        try { emptyServiceEstimateRejected(); passed++; System.out.println("PASS emptyServiceEstimateRejected"); } catch (Throwable e) { failures.add("emptyServiceEstimateRejected: "+e); }
        try { negativeServiceFeeRejected(); passed++; System.out.println("PASS negativeServiceFeeRejected"); } catch (Throwable e) { failures.add("negativeServiceFeeRejected: "+e); }
        try { duplicateServiceIdRejected(); passed++; System.out.println("PASS duplicateServiceIdRejected"); } catch (Throwable e) { failures.add("duplicateServiceIdRejected: "+e); }
        try { allergyRequiresAcknowledgement(); passed++; System.out.println("PASS allergyRequiresAcknowledgement"); } catch (Throwable e) { failures.add("allergyRequiresAcknowledgement: "+e); }
        try { outageBlocksActivation(); passed++; System.out.println("PASS outageBlocksActivation"); } catch (Throwable e) { failures.add("outageBlocksActivation: "+e); }
        try { recoveredHistoryEnablesActivation(); passed++; System.out.println("PASS recoveredHistoryEnablesActivation"); } catch (Throwable e) { failures.add("recoveredHistoryEnablesActivation: "+e); }
        try { draftCannotActivateWithoutReview(); passed++; System.out.println("PASS draftCannotActivateWithoutReview"); } catch (Throwable e) { failures.add("draftCannotActivateWithoutReview: "+e); }
        try { draftCannotActivateWithoutEstimate(); passed++; System.out.println("PASS draftCannotActivateWithoutEstimate"); } catch (Throwable e) { failures.add("draftCannotActivateWithoutEstimate: "+e); }
        try { validApprovalActivatesCourse(); passed++; System.out.println("PASS validApprovalActivatesCourse"); } catch (Throwable e) { failures.add("validApprovalActivatesCourse: "+e); }
        try { declineLeavesDraftAndRetainsEstimate(); passed++; System.out.println("PASS declineLeavesDraftAndRetainsEstimate"); } catch (Throwable e) { failures.add("declineLeavesDraftAndRetainsEstimate: "+e); }
        try { wrongClientCannotApprove(); passed++; System.out.println("PASS wrongClientCannotApprove"); } catch (Throwable e) { failures.add("wrongClientCannotApprove: "+e); }
        try { draftEditInvalidatesPendingEstimate(); passed++; System.out.println("PASS draftEditInvalidatesPendingEstimate"); } catch (Throwable e) { failures.add("draftEditInvalidatesPendingEstimate: "+e); }
        try { itemisedEstimateIncludesProceduresAndVaccinations(); passed++; System.out.println("PASS itemisedEstimateIncludesProceduresAndVaccinations"); } catch (Throwable e) { failures.add("itemisedEstimateIncludesProceduresAndVaccinations: "+e); }
        try { duplicateAssignmentRejected(); passed++; System.out.println("PASS duplicateAssignmentRejected"); } catch (Throwable e) { failures.add("duplicateAssignmentRejected: "+e); }
        try { specialtyMismatchRejected(); passed++; System.out.println("PASS specialtyMismatchRejected"); } catch (Throwable e) { failures.add("specialtyMismatchRejected: "+e); }
        try { assignedSpecialistCanRecordProgress(); passed++; System.out.println("PASS assignedSpecialistCanRecordProgress"); } catch (Throwable e) { failures.add("assignedSpecialistCanRecordProgress: "+e); }
        try { unauthorisedChangeRejected(); passed++; System.out.println("PASS unauthorisedChangeRejected"); } catch (Throwable e) { failures.add("unauthorisedChangeRejected: "+e); }
        try { clientMayRequestButNotApplyChange(); passed++; System.out.println("PASS clientMayRequestButNotApplyChange"); } catch (Throwable e) { failures.add("clientMayRequestButNotApplyChange: "+e); }
        try { unchangedCostAmendmentApplies(); passed++; System.out.println("PASS unchangedCostAmendmentApplies"); } catch (Throwable e) { failures.add("unchangedCostAmendmentApplies: "+e); }
        try { changedCostWaitsForAgreement(); passed++; System.out.println("PASS changedCostWaitsForAgreement"); } catch (Throwable e) { failures.add("changedCostWaitsForAgreement: "+e); }
        try { rejectedChangeLeavesAgreedPlan(); passed++; System.out.println("PASS rejectedChangeLeavesAgreedPlan"); } catch (Throwable e) { failures.add("rejectedChangeLeavesAgreedPlan: "+e); }
        try { acceptedChangeAppliesNewPlan(); passed++; System.out.println("PASS acceptedChangeAppliesNewPlan"); } catch (Throwable e) { failures.add("acceptedChangeAppliesNewPlan: "+e); }
        try { blankReasonRejected(); passed++; System.out.println("PASS blankReasonRejected"); } catch (Throwable e) { failures.add("blankReasonRejected: "+e); }
        try { noOpAmendmentRejected(); passed++; System.out.println("PASS noOpAmendmentRejected"); } catch (Throwable e) { failures.add("noOpAmendmentRejected: "+e); }
        try { staleVersionRejected(); passed++; System.out.println("PASS staleVersionRejected"); } catch (Throwable e) { failures.add("staleVersionRejected: "+e); }
        try { competingWritesOneWinner(); passed++; System.out.println("PASS competingWritesOneWinner"); } catch (Throwable e) { failures.add("competingWritesOneWinner: "+e); }
        try { draftCannotCancel(); passed++; System.out.println("PASS draftCannotCancel"); } catch (Throwable e) { failures.add("draftCannotCancel: "+e); }
        try { cancelKeepsHistoryAndRejectedPendingAmendment(); passed++; System.out.println("PASS cancelKeepsHistoryAndRejectedPendingAmendment"); } catch (Throwable e) { failures.add("cancelKeepsHistoryAndRejectedPendingAmendment: "+e); }
        try { activeCannotRestart(); passed++; System.out.println("PASS activeCannotRestart"); } catch (Throwable e) { failures.add("activeCannotRestart: "+e); }
        try { restartFeeChargedOncePerEvent(); passed++; System.out.println("PASS restartFeeChargedOncePerEvent"); } catch (Throwable e) { failures.add("restartFeeChargedOncePerEvent: "+e); }
        try { restartRequiresRightClient(); passed++; System.out.println("PASS restartRequiresRightClient"); } catch (Throwable e) { failures.add("restartRequiresRightClient: "+e); }
        try { completeStoresFinalCostAndDate(); passed++; System.out.println("PASS completeStoresFinalCostAndDate"); } catch (Throwable e) { failures.add("completeStoresFinalCostAndDate: "+e); }
        try { completionRejectsNegativeCostAndEarlyDate(); passed++; System.out.println("PASS completionRejectsNegativeCostAndEarlyDate"); } catch (Throwable e) { failures.add("completionRejectsNegativeCostAndEarlyDate: "+e); }
        try { pendingAmendmentBlocksCompletion(); passed++; System.out.println("PASS pendingAmendmentBlocksCompletion"); } catch (Throwable e) { failures.add("pendingAmendmentBlocksCompletion: "+e); }
        try { bridgeAllChargeTypesClientAndInsurance(); passed++; System.out.println("PASS bridgeAllChargeTypesClientAndInsurance"); } catch (Throwable e) { failures.add("bridgeAllChargeTypesClientAndInsurance: "+e); }
        try { insuranceCalculatesBalanceAndSurcharge(); passed++; System.out.println("PASS insuranceCalculatesBalanceAndSurcharge"); } catch (Throwable e) { failures.add("insuranceCalculatesBalanceAndSurcharge: "+e); }
        try { policyOwnershipAndActiveChecked(); passed++; System.out.println("PASS policyOwnershipAndActiveChecked"); } catch (Throwable e) { failures.add("policyOwnershipAndActiveChecked: "+e); }
        try { insuranceSurchargeRequiresConsent(); passed++; System.out.println("PASS insuranceSurchargeRequiresConsent"); } catch (Throwable e) { failures.add("insuranceSurchargeRequiresConsent: "+e); }
        try { duplicateSettlementRejected(); passed++; System.out.println("PASS duplicateSettlementRejected"); } catch (Throwable e) { failures.add("duplicateSettlementRejected: "+e); }
        try { billedServiceCannotBeRepriced(); passed++; System.out.println("PASS billedServiceCannotBeRepriced"); } catch (Throwable e) { failures.add("billedServiceCannotBeRepriced: "+e); }
        try { restartFeeCanBeSettledSeparately(); passed++; System.out.println("PASS restartFeeCanBeSettledSeparately"); } catch (Throwable e) { failures.add("restartFeeCanBeSettledSeparately: "+e); }
        try { managementListingRestrictedAndFiltered(); passed++; System.out.println("PASS managementListingRestrictedAndFiltered"); } catch (Throwable e) { failures.add("managementListingRestrictedAndFiltered: "+e); }
        try { collectionsCannotBeModifiedExternally(); passed++; System.out.println("PASS collectionsCannotBeModifiedExternally"); } catch (Throwable e) { failures.add("collectionsCannotBeModifiedExternally: "+e); }
        try { noReadForUnassignedPractitioner(); passed++; System.out.println("PASS noReadForUnassignedPractitioner"); } catch (Throwable e) { failures.add("noReadForUnassignedPractitioner: "+e); }
        try { auditRecordsActorTimeAndVersion(); passed++; System.out.println("PASS auditRecordsActorTimeAndVersion"); } catch (Throwable e) { failures.add("auditRecordsActorTimeAndVersion: "+e); }
        try { duplicatePaymentIdAcrossServicesRejected(); passed++; System.out.println("PASS duplicatePaymentIdAcrossServicesRejected"); } catch (Throwable e) { failures.add("duplicatePaymentIdAcrossServicesRejected: "+e); }
        try { pendingAmendmentBlocksSettlement(); passed++; System.out.println("PASS pendingAmendmentBlocksSettlement"); } catch (Throwable e) { failures.add("pendingAmendmentBlocksSettlement: "+e); }
        try { paymentCannotExceedDue(); passed++; System.out.println("PASS paymentCannotExceedDue"); } catch (Throwable e) { failures.add("paymentCannotExceedDue: "+e); }
        try { policyRateOutsideUnitIntervalRejected(); passed++; System.out.println("PASS policyRateOutsideUnitIntervalRejected"); } catch (Throwable e) { failures.add("policyRateOutsideUnitIntervalRejected: "+e); }
        try { amendmentCannotRemoveAllServices(); passed++; System.out.println("PASS amendmentCannotRemoveAllServices"); } catch (Throwable e) { failures.add("amendmentCannotRemoveAllServices: "+e); }
        try { reviewResetsOnHistoryRefresh(); passed++; System.out.println("PASS reviewResetsOnHistoryRefresh"); } catch (Throwable e) { failures.add("reviewResetsOnHistoryRefresh: "+e); }
        try { noPaymentForDraftCourse(); passed++; System.out.println("PASS noPaymentForDraftCourse"); } catch (Throwable e) { failures.add("noPaymentForDraftCourse: "+e); }
        try { completionRejectsDraft(); passed++; System.out.println("PASS completionRejectsDraft"); } catch (Throwable e) { failures.add("completionRejectsDraft: "+e); }
        try { completionRejectsFractionOfPenny(); passed++; System.out.println("PASS completionRejectsFractionOfPenny"); } catch (Throwable e) { failures.add("completionRejectsFractionOfPenny: "+e); }
        try { staleDraftApprovalRejected(); passed++; System.out.println("PASS staleDraftApprovalRejected"); } catch (Throwable e) { failures.add("staleDraftApprovalRejected: "+e); }
        try { staleDraftRejectionCannotRejectNewEstimate(); passed++; System.out.println("PASS staleDraftRejectionCannotRejectNewEstimate"); } catch (Throwable e) { failures.add("staleDraftRejectionCannotRejectNewEstimate: "+e); }
        try { staleAmendmentDecisionCannotAcceptNewProposal(); passed++; System.out.println("PASS staleAmendmentDecisionCannotAcceptNewProposal"); } catch (Throwable e) { failures.add("staleAmendmentDecisionCannotAcceptNewProposal: "+e); }
        try { bridgePricesMatchEstimateForAllServices(); passed++; System.out.println("PASS bridgePricesMatchEstimateForAllServices"); } catch (Throwable e) { failures.add("bridgePricesMatchEstimateForAllServices: "+e); }
        try { enteredFeesRequireWholePennies(); passed++; System.out.println("PASS enteredFeesRequireWholePennies"); } catch (Throwable e) { failures.add("enteredFeesRequireWholePennies: "+e); }
        try { derivedInsuranceAmountsRoundToPennies(); passed++; System.out.println("PASS derivedInsuranceAmountsRoundToPennies"); } catch (Throwable e) { failures.add("derivedInsuranceAmountsRoundToPennies: "+e); }
        try { coverageDecisionContainsServiceType(); passed++; System.out.println("PASS coverageDecisionContainsServiceType"); } catch (Throwable e) { failures.add("coverageDecisionContainsServiceType: "+e); }
        try { insuranceSettlementPassesServiceTypeToAdapter(); passed++; System.out.println("PASS insuranceSettlementPassesServiceTypeToAdapter"); } catch (Throwable e) { failures.add("insuranceSettlementPassesServiceTypeToAdapter: "+e); }
        try { insuranceRejectsMismatchedCoverageDecision(); passed++; System.out.println("PASS insuranceRejectsMismatchedCoverageDecision"); } catch (Throwable e) { failures.add("insuranceRejectsMismatchedCoverageDecision: "+e); }
        failures.forEach(System.err::println);
        System.out.println("Scenarios: "+(passed+failures.size())+", passed: "+passed+", failed: "+failures.size());
        if (!failures.isEmpty()) throw new AssertionError("Verification failures: "+failures.size());
    }
}
