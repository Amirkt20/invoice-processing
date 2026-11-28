package lsit.invoices.api.rest.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import lsit.invoices.core.model.Payment;

public record PaymentResponse(UUID id, BigDecimal amount, LocalDate paidDate, String confirmedBy) {

    public static PaymentResponse from(Payment p) {
        return p == null ? null : new PaymentResponse(p.id(), p.amount().amount(), p.paidDate(),
                "system".equals(p.confirmedBy()) ? "system" : "Finance Manager");
    }
}
