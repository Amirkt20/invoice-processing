package lsit.invoices.infrastructure.archive;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import lsit.invoices.application.InvoiceFinishedEvent;
import lsit.invoices.core.repository.InvoiceArchive;

/**
 * Archives an invoice only after its transaction is committed, so the archive never contains
 * something the database rolled back. If the archive is down, the invoice process continues;
 * the database is the source of truth and the document can be written again later.
 */
@Component
public class ArchiveOnFinish {

    private static final Logger log = LoggerFactory.getLogger(ArchiveOnFinish.class);

    private final InvoiceArchive archive;

    public ArchiveOnFinish(InvoiceArchive archive) {
        this.archive = archive;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onFinished(InvoiceFinishedEvent event) {
        try {
            archive.store(event.invoice());
        } catch (RuntimeException e) {
            log.warn("Could not archive invoice {}: {}", event.invoice().id(), e.getMessage());
        }
    }
}
