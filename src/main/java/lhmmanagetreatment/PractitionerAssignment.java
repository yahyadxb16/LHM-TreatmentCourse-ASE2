package lhmmanagetreatment;

import java.util.Objects;

public record PractitionerAssignment(String assignmentId, Practitioner practitioner, String assignedRole) {
    public PractitionerAssignment {
        assignmentId = Money.required(assignmentId, "Assignment ID");
        Objects.requireNonNull(practitioner, "Practitioner");
        assignedRole = Money.required(assignedRole, "Assigned role");
    }
}
