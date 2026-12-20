package lhmmanagetreatment;

import java.util.Objects;

public record Practitioner(String practitionerId, String fullName, String specialty, Role role) {
    public Practitioner {
        practitionerId = Money.required(practitionerId, "Practitioner ID");
        fullName = Money.required(fullName, "Name");
        specialty = Money.required(specialty, "Specialty");
        Objects.requireNonNull(role, "Role");
    }
}
