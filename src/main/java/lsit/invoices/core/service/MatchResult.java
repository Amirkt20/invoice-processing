package lsit.invoices.core.service;

import java.util.List;

import lsit.invoices.core.model.Money;

/**
 * Outcome of the three-way match.
 * maxPayable = delivered quantity x order price, the most we would ever pay for this order (R6).
 */
public record MatchResult(boolean matched, List<String> problems, int quantityDelivered, Money maxPayable) {

    public MatchResult {
        problems = List.copyOf(problems);
    }
}
