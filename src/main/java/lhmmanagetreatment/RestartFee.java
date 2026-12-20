package lhmmanagetreatment;

import java.math.BigDecimal;

public record RestartFee(String eventId, BigDecimal amount) {
    public RestartFee {
        eventId = Money.required(eventId, "Restart event ID");
        amount = Money.exactAmount(amount);
    }
}
