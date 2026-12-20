package lhmmanagetreatment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

final class Money {
    private Money() { }
    static BigDecimal amount(BigDecimal value) {
        Objects.requireNonNull(value, "Amount");
        if (value.signum() < 0) throw new IllegalArgumentException("Negative amount");
        return value.setScale(2, RoundingMode.HALF_UP);
    }
    static BigDecimal exactAmount(BigDecimal value) {
        Objects.requireNonNull(value, "Amount");
        if (value.signum() < 0 || value.stripTrailingZeros().scale() > 2)
            throw new IllegalArgumentException("Amount must be non-negative and in whole pennies");
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }
    static BigDecimal rate(BigDecimal value) {
        Objects.requireNonNull(value, "Rate");
        if (value.signum() < 0 || value.compareTo(BigDecimal.ONE) > 0)
            throw new IllegalArgumentException("Rate must be between 0 and 1");
        return value;
    }
    static BigDecimal zero() { return new BigDecimal("0.00"); }
    static String required(String value, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(label + " required");
        return value.trim();
    }
}
