package lhmmanagetreatment;

public interface IAllocation {
    PractitionerAssignment assign(String assignmentId, Practitioner practitioner, String specialty);
}
