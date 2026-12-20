package lhmmanagetreatment;

import java.util.List;

public record MedicalHistory(String recordId, List<String> allergies) {
    public MedicalHistory {
        recordId = Money.required(recordId, "Record ID");
        allergies = List.copyOf(allergies);
    }
    public boolean hasAlert() { return !allergies.isEmpty(); }
}
