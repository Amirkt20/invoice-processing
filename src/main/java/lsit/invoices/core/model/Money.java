package lsit.invoices.core.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

import lsit.invoices.core.exception.InvalidInputException;

/**
 * An amount in euro. Value object: no identity, never changed after creation.
 * Always stored with exactly two decimals so that 10.0 and 10.00 are the same amount.
 */
public record Money(BigDecimal amount) implements Comparable<Money> {

    public static final Money ZERO = new Money(BigDecimal.ZERO);

    public Money {
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() < 0) {
            throw new InvalidInputException("Amounts must not be negative");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new InvalidInputException("Amounts can have at most two decimals: " + amount.toPlainString());
        }
        amount = amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    public static Money euro(String amount) {
        return new Money(new BigDecimal(amount));
    }

    public static Money of(BigDecimal amount) {
        return new Money(amount);
    }

    public Money times(int quantity) {
        return new Money(amount.multiply(BigDecimal.valueOf(quantity)));
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isGreaterThan(Money other) {
        return compareTo(other) > 0;
    }

    public static Money min(Money a, Money b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    @Override
    public int compareTo(Money other) {
        return amount.compareTo(other.amount);
    }

    @Override
    public String toString() {
        return "EUR " + amount.toPlainString();
    }
}
