# ASE1 to ASE2 traceability

Source design: 20 November 2026, LH Medical Company (LHM), Treatment Course Management,
UC-TC-01. The project implements this use case, not the separate Modify Treatment Course use case.
The mapping below is a traceability comparison, not a claim of identical UML and Java
signatures. ASE2 preserves the original use case, architecture and Bridge roles while
refining selected interfaces and operations for executable behavior.

| ASE1 source | Implementation | Verification examples |
|---|---|---|
| pp. 3–5, UC-TC-01 main and alternative flows | TreatmentManager, TreatmentCourse, gateway and estimate lifecycle | validApprovalActivatesCourse, declineLeavesDraftAndRetainsEstimate, outageBlocksActivation |
| pp. 6–9, core UML classes | Client, Practitioner, PractitionerAssignment, MedicalHistory, TreatmentService, CostEstimate, PaymentRecord, InsurancePolicy, TreatmentCourse | collectionsCannotBeModifiedExternally, unique IDs, itemised estimate |
| pp. 8–10, facade operations | ITreatmentCourse and TreatmentManager; parameters include IDs, actor, dates and displayed estimate revision ID | creationRequiresContactPractitioner, managementListingRestrictedAndFiltered |
| pp. 10–12, activation sequence | draft creation, getHistory, reviewHistory, repeated addService, submitEstimate, accept/reject | draftCannotActivateWithoutReview, validApprovalActivatesCourse, declineLeavesDraftAndRetainsEstimate |
| pp. 5, 12, amendments/cancellation/restart and completion | CourseChange, pending estimate, decision, cancel, RestartFee, complete | changedCostWaitsForAgreement, rejectedChangeLeavesAgreedPlan, restartFeeChargedOncePerEvent, completeStoresFinalCostAndDate |
| pp. 13–15, Bridge pattern | TreatmentCharge, ConsultationCharge, ProcedureCharge, VaccinationCharge, SettlementMethod, ClientSettlement, InsuranceSettlement | bridgeAllChargeTypesClientAndInsurance, insuranceCalculatesBalanceAndSurcharge |
| pp. 16–20, component interfaces | ITreatmentCourse, IMedicalHistory/MedicalRecordGateway, IAllocation, IBilling, ISettlement/SettlementMethod, IInsuranceService, CoverageDecision | outageBlocksActivation, specialtyMismatchRejected, policyOwnershipAndActiveChecked, coverageDecisionContainsServiceType |
| pp. 21–23, R1 missed history / R6 EDMS outage | fail-closed gateway; explicit review | outageBlocksActivation, recoveredHistoryEnablesActivation |
| p. 21, R2 omitted fee | itemised BigDecimal totals, provider fees, surcharge consent | itemisedEstimateIncludesProceduresAndVaccinations, staleDraftApprovalRejected, insuranceSurchargeRequiresConsent |
| p. 21, R3 wrong specialist | specialty check and authorization | specialtyMismatchRejected |
| pp. 21–22, R4 lost changes | version check and synchronized application writes | staleVersionRejected, competingWritesOneWinner |
| pp. 21–22, R5 privacy | explicit actor IDs and role checks; summary omits clinical data | noReadForUnassignedPractitioner, wrongClientCannotApprove |
| pp. 21–22, R7 duplicated restart fee | event ID, unique fee lines, separate settlement | restartFeeChargedOncePerEvent, restartFeeCanBeSettledSeparately |

## Interface and operation refinements

The original ASE1 diagrams remain the design baseline. An updated implementation diagram
should be labelled as ASE2, rather than presented as the original ASE1 submission.

| Original ASE1 operation | ASE2 implementation signature | Rationale |
|---|---|---|
| createCourse(clientId) | createCourse(courseId, clientId, practitionerId, start, end) | Identifies the new course, authorized practitioner and date range. |
| submitEstimate(courseId) | submitEstimate(courseId, practitionerId) | Verifies the originating practitioner. |
| approveEstimate(courseId) | approveEstimate(courseId, clientId, estimateId) | Validates the linked client and exact estimate revision. |
| rejectEstimate(courseId) | rejectEstimate(courseId, clientId, estimateId) | Rejects only the revision actually displayed to the client. |
| updateCourse(courseId, changes) | updateCourse(courseId, practitionerId, expectedVersion, CourseChange) | Adds authorization, optimistic version checking and a recorded reason. |
| cancelCourse(courseId) | cancelCourse(courseId, actorId, reason) | Captures actor identity and reason. |
| restartCourse(courseId) | restartCourse(courseId, practitionerId, consentingClientId, eventId) | Records consent and prevents duplicated restart fees. |
| completeCourse(courseId, finalCost, completedOn) | completeCourse(courseId, practitionerId, cost, date) | Authorizes completion and validates recorded cost and date. |
| listCourses(filter) | listCourses(managerId, filter) | Restricts course summaries to the site manager. |
| No standalone amendment-decision operation | decideAmendment(courseId, clientId, estimateId, accept) | Explicitly handles ASE1 alternative A3, which requires revised client agreement when the course cost changes. |
| IBilling.calculateEstimate(courseId) | calculateEstimate(List<TreatmentService>, restartFees) | Passes the exact set of proposed items and fees; the billing component does not need a course repository or knowledge of course lifecycle. |
| IBilling.createCharge(serviceId) | createCharge(TreatmentService, SettlementMethod) | Receives resolved service data and its selected payment mechanism; IDs are resolved by TreatmentManager. |
| IInsuranceService.assessCoverage(policyId, serviceType, amount): CoverageDecision | assessCoverage(String policyId, ServiceType serviceType, BigDecimal amount): CoverageDecision | Retains the original interface shape; the separate insurance assessment is converted to PaymentResult only by InsuranceSettlement. |
| ISettlement.settle(amount, courseId, policyId?) | settle(BigDecimal amount, String courseId, String policyId): PaymentResult | Retains the three-argument Bridge contract; null policy is used for direct client payments. |

### Fig. 2 entity operations

| ASE1 member | ASE2 realization |
|---|---|
| Client.requestCourse() | TreatmentManager.createCourse with registered client identity; Client stores immutable identifying data. |
| Client.acceptEstimate() | TreatmentManager.approveEstimate checks client identity and revision; CostEstimate.accept returns an accepted estimate. |
| Practitioner.reviewHistory() | TreatmentManager.reviewHistory verifies the practitioner; TreatmentCourse.reviewHistory records the review. |
| Practitioner.recordProgress() | TreatmentManager.recordProgress verifies clinical assignment and stores the event in the course audit. |
| PractitionerAssignment.assign() / release() | AllocationService.assign, TreatmentManager.assignSpecialist / releaseSpecialist; assignment values stay immutable. |
| TreatmentService.updateFee(fee): void | TreatmentService.updateFee(BigDecimal): TreatmentService returns a replacement value. A revised list is submitted via updateCourse rather than mutating a previous agreed estimate. Typed factories simplify initial construction. |

Actor actions are handled by the application facade rather than duplicating workflow logic
inside identity records. The corresponding operations in the course aggregate enforce the
state transition and preserve the original use-case responsibilities.

### Additional model elements

| ASE2 addition or refinement | Purpose |
|---|---|
| CourseChange and TreatmentCourse.pendingChange | Keep the proposed changes separate from the accepted course until client agreement. |
| RestartFee | Store an additional fee as an identifiable event; prevent duplicates. |
| AuditEntry | Retain actor identity, reason, time and version of lifecycle actions. |
| TreatmentCourse.version | Detect stale concurrent updates in the single-instance prototype. |
| PaymentResult | Already named in the ASE1 Bridge and component model, now implemented as an immutable settlement result. |
| CoverageDecision | Already named in the ASE1 insurance component, now represented separately from the settlement result. |
| Money and ChargePricing | Centralize precision validation and agreed service-price formulas. |
| Role and ServiceType enums | Refine the original String-valued role and serviceType attributes to controlled sets of values. |
| InsurancePolicy.coverageRate and active | Supply illustrative numeric coverage and policy eligibility for the simulated adapter. |
| Other helper interfaces, enums, exception and verification classes | Represent the proposed component contracts and support executable validation and testing, rather than new clinical workflows. |

The class structure, signature changes and additions should be explicitly labelled as
ASE2 implementation refinements when explaining the link to the ASE1 UML.

## Implementation refinements and limitations
- Java record classes provide immutable values, and the aggregate exposes defensive lists. State
  mutators are package-private; the facade is the authorization boundary. It adds actor IDs,
  dates and expected version to the proposed UML signature rather than accepting anonymous edits.
  Client decisions also identify the exact displayed estimate revision, preventing a stale
  response from accepting or rejecting a newer proposal.
- Services are modelled as the three illustrative ASE1 charge categories; prices are synthetic.
  Procedure charges include a provider fee, vaccinations use unit price times dose count.
  ChargePricing shares these three pricing formulas between the priced service and Bridge
  abstractions without constructing settlement objects during estimates.
  All monetary values use GBP and BigDecimal with two decimal places. Entered prices must be in whole pennies; derived insurance amounts are rounded to the nearest penny. A configurable GBP 35
  restart charge is an invented demonstration value, not a statement of LHM policy.
- Insurance coverage and surcharge are illustrative flat policy rates, not real insurer APIs.
  CoverageDecision carries the service type and policy ID; the prototype uses a consistent
  rate across service types because no service-specific rates were supplied.
  Insurance coverage is calculated on the agreed service amount; the surcharge is additional
  and explicitly accepted before settlement. The course estimate excludes optional insurance
  surcharge; it is separately visible in the payment result. Final clinical cost is entered by the practitioner.
- An unchanged-price amendment uses the existing cost agreement, with an audit entry and an
  accepted equivalent-cost revision. A changed price stays pending until the course client accepts.
  Rejected estimates are retained; replacing a draft plan supersedes an undecided estimate.
- Client amendment requests are recorded; clinical staff prepare the actual update.
  Billed services cannot be removed or repriced: credit notes/refunds are outside this prototype.
- Cancellation retains records; restart uses the previous reviewed plan, records client
  consent for the fee and prevents repeated event IDs. A real system would require fresh
  clinical assessment and a configurable restart eligibility policy.
- Simulated records, policy lookup and in-memory course store have no live patient data,
  payment processing, clinical decisions, real user authentication or distributed transaction.
  IDs represent already-authenticated actors in an educational demonstration. A deployed
  service must use authenticated principals, restricted views and persisted audit records.
- Version checks protect edits inside one TreatmentManager instance only. Real global
  deployments need database transactions and conflict reconciliation.
