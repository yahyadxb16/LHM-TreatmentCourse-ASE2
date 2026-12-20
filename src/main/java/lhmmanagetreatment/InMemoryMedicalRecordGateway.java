package lhmmanagetreatment;

import java.util.Map;
import java.util.LinkedHashMap;

public final class InMemoryMedicalRecordGateway implements MedicalRecordGateway {
    private final Map<String, MedicalHistory> records = new LinkedHashMap<>();
    private boolean available = true;
    public synchronized void put(String clientId, MedicalHistory history) {
        records.put(Money.required(clientId, "Client ID"), java.util.Objects.requireNonNull(history));
    }
    public synchronized void setAvailable(boolean available) { this.available = available; }
    @Override public synchronized MedicalHistory getHistory(String clientId) {
        if (!available || !records.containsKey(clientId))
            throw new RecordUnavailableException("Medical history unavailable");
        return records.get(clientId);
    }
}
