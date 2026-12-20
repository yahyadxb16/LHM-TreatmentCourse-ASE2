# OCL and implementation mapping

The OCL expressions in business-rules.ocl are the model-level specification.
The Java program executes corresponding guards and invariant checks; it does not
embed an OCL interpreter. Validate the specification in an OCL-capable modeling
tool against a matching UML model before claiming tool validation.

| Named rule | Java enforcement | Example scenario |
|---|---|---|
| ExactlyOneClient | TreatmentCourse constructor; OclContracts.invariant | creationRequiresRegisteredClient |
| ValidDateRange | OclContracts.validEnd | invalidDateRangeRejected |
| UniqueServiceIds | OclContracts.uniqueServices | duplicateServiceIdRejected |
| HistoryReviewedBeforeActivation | OclContracts.activation; reviewHistory | outageBlocksActivation |
| ActiveHasServices | OclContracts.activation; proposeChange | emptyServiceEstimateRejected |
| ActiveHasAcceptedEstimate | OclContracts.activation and invariant | validApprovalActivatesCourse |
| PendingDraftEstimate / AcceptedExactEstimate / PendingEstimateIdentity | TreatmentCourse.requirePendingEstimate and approveEstimate | staleDraftApprovalRejected, staleDraftRejectionCannotRejectNewEstimate, staleAmendmentDecisionCannotAcceptNewProposal |
| RejectLeavesDraft | TreatmentCourse.rejectEstimate | declineLeavesDraftAndRetainsEstimate |
| EditableActiveCourse / ChangedCostRequiresClientDecision | TreatmentCourse.proposeChange | changedCostWaitsForAgreement, unchangedCostAmendmentApplies |
| RejectedChangeRetainsAgreedPlan | TreatmentCourse.decideChange | rejectedChangeLeavesAgreedPlan |
| ApprovedChangeAppliesProposal | TreatmentCourse.decideChange | acceptedChangeAppliesNewPlan |
| CancelActiveOnly | TreatmentCourse.cancel | draftCannotCancel |
| RestartCancelledOnly / UniqueRestartEvent / ExactlyOneNewFee | TreatmentCourse.restart | restartFeeChargedOncePerEvent |
| CompletionValues / NonNegativeCost / WholePennies / ValidCompletionDate | OclContracts.completion/invariant | completionRejectsNegativeCostAndEarlyDate, completionRejectsFractionOfPenny |
| EstimateMatchesItems | CostEstimate constructor, BillingService | itemisedEstimateIncludesProceduresAndVaccinations |
| CoverageNotGreaterThanServiceAmount | CoverageDecision constructor | coverageDecisionContainsServiceType, insuranceCalculatesBalanceAndSurcharge |
| SettlementWithinAmountDue | PaymentResult constructor | insuranceCalculatesBalanceAndSurcharge |
| UniquePaymentId | TreatmentManager.ensurePaymentAllowed, TreatmentCourse.recordSettlement | duplicatePaymentIdAcrossServicesRejected |
| AssignmentReferencesOnePractitioner | PractitionerAssignment constructor, AllocationService | specialtyMismatchRejected |

Model associations: Client 1 — 0..* TreatmentCourse; Client 1 — 0..1 MedicalHistory;
TreatmentCourse 1 — 0..* TreatmentService/CostEstimate/PractitionerAssignment/PaymentRecord;
each assignment references exactly one Practitioner; each initial service charge uses exactly
one SettlementMethod. Draft courses can have zero services and estimates; active and completed
courses require at least one agreed service and a matching accepted estimate.

Additional Java rules handle identity/role restrictions, version conflicts, blank reasons,
specialty matching, insurance ownership/consent, and preventing duplicate billing. These
are explicit implementation controls beyond the core OCL examples.
