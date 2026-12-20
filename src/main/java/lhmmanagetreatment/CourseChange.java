package lhmmanagetreatment;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public record CourseChange(List<TreatmentService> services, LocalDate expectedEnd, String reason) {
    public CourseChange {
        services = List.copyOf(services);
        Objects.requireNonNull(expectedEnd);
        reason = Money.required(reason, "Reason");
    }
}
