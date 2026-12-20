package lhmmanagetreatment;

import java.time.Instant;

public record AuditEntry(String actorId, String action, String reason, Instant timestamp, long version) { }
