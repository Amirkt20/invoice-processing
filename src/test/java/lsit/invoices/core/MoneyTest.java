package lsit.invoices.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import lsit.invoices.core.exception.InvalidInputException;
import lsit.invoices.core.model.Money;

class MoneyTest {

    @Test
    void noFloatingPointErrors() {
        // with double, 10.1 * 3 = 30.299999999999997
        assertEquals(Money.euro("30.30"), Money.euro("10.10").times(3));
    }

    @Test
    void sameAmountWithDifferentScaleIsEqual() {
        assertEquals(Money.euro("10"), Money.euro("10.00"));
    }

    @Test
    void moreThanTwoDecimalsIsRefused() {
        assertThrows(InvalidInputException.class, () -> Money.euro("10.001"));
    }

    @Test
    void negativeIsRefused() {
        assertThrows(InvalidInputException.class, () -> new Money(new BigDecimal("-1")));
    }

    @Test
    void comparison() {
        assertTrue(Money.euro("5000.01").isGreaterThan(Money.euro("5000")));
        assertEquals(Money.euro("4"), Money.min(Money.euro("4"), Money.euro("5")));
    }
}
