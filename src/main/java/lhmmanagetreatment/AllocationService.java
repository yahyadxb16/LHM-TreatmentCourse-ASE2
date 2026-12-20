package lhmmanagetreatment;

public final class AllocationService implements IAllocation {
    @Override public PractitionerAssignment assign(String assignmentId, Practitioner practitioner, String specialty) {
        String required = Money.required(specialty, "Required specialty");
        if (practitioner.role() != Role.SURGEON && practitioner.role() != Role.CONSULTANT)
            throw new IllegalArgumentException("Assigned specialist must be a surgeon or consultant");
        if (!practitioner.specialty().equalsIgnoreCase(required))
            throw new IllegalArgumentException("Specialty mismatch");
        return new PractitionerAssignment(assignmentId, practitioner, required);
    }
}
