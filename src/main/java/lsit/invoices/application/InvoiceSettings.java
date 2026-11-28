package lsit.invoices.application;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lsit.invoices.core.model.ApprovalPolicy;
import lsit.invoices.core.model.Money;

/** app.invoices.approval-limit in application.yml (R7). Default EUR 5,000. */
@ConfigurationProperties(prefix = "app.invoices")
public record InvoiceSettings(BigDecimal approvalLimit) {

    public InvoiceSettings {
        if (approvalLimit == null) {
            approvalLimit = new BigDecimal("5000.00");
        }
    }

    public ApprovalPolicy approvalPolicy() {
        return new ApprovalPolicy(Money.of(approvalLimit));
    }
}
