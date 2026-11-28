package lsit.invoices.core.model;

import java.time.LocalDate;
import java.util.UUID;

/** The (simulated) transfer for one invoice. Exactly one per paid invoice. */
public record Payment(UUID id, UUID invoiceId, Money amount, LocalDate paidDate, String confirmedBy) {
}
