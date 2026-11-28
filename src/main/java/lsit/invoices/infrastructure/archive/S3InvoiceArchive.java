package lsit.invoices.infrastructure.archive;

import java.net.URI;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.repository.InvoiceArchive;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes one JSON document per finished invoice to an S3 compatible bucket (MinIO, AWS ...).
 * Key layout: {prefix}{year}/{month}/{supplierId}/{invoiceId}.json
 * Year and month first, so old years can be moved to cheaper storage or deleted by prefix;
 * the supplier next, so all documents of one supplier in one month can be listed with one call.
 */
@Repository
@ConditionalOnProperty(name = "app.archive.type", havingValue = "s3")
public class S3InvoiceArchive implements InvoiceArchive {

    private static final Logger log = LoggerFactory.getLogger(S3InvoiceArchive.class);

    private final S3Client s3;
    private final String bucket;
    private final String prefix;
    private final JsonMapper json;

    public S3InvoiceArchive(
            @Value("${app.archive.s3.bucket}") String bucket,
            @Value("${app.archive.s3.access-key}") String accessKey,
            @Value("${app.archive.s3.secret-key}") String secretKey,
            @Value("${app.archive.s3.endpoint-url}") String endpointUrl,
            @Value("${app.archive.s3.prefix:invoices/}") String prefix,
            JsonMapper json) {
        this.bucket = bucket;
        this.prefix = prefix;
        this.json = json;
        this.s3 = S3Client.builder()
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
                .endpointOverride(URI.create(endpointUrl))
                .forcePathStyle(true)            // bucket in the path, works without wildcard DNS (MinIO)
                .region(Region.of("us-east-1"))  // needed for request signing; MinIO expects the default
                .build();
        createBucketIfMissing();
    }

    private void createBucketIfMissing() {
        try {
            s3.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (NoSuchBucketException e) {
            try {
                s3.createBucket(b -> b.bucket(bucket));
                log.info("Created archive bucket {}", bucket);
            } catch (BucketAlreadyOwnedByYouException alreadyThere) {
                // another instance was faster, fine
            }
        }
    }

    @Override
    public void store(Invoice invoice) {
        s3.putObject(b -> b.bucket(bucket).key(keyFor(invoice)).contentType("application/json"),
                RequestBody.fromString(json.writeValueAsString(document(invoice))));
    }

    String keyFor(Invoice invoice) {
        var date = invoice.submittedAt().atZone(ZoneOffset.UTC);
        return "%s%d/%02d/%s/%s.json".formatted(prefix, date.getYear(), date.getMonthValue(),
                invoice.supplierId(), invoice.id());
    }

    private static Map<String, Object> document(Invoice i) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("id", i.id().toString());
        doc.put("invoiceNumber", i.invoiceNumber());
        doc.put("supplierId", i.supplierId().toString());
        doc.put("purchaseOrderId", i.purchaseOrderId().toString());
        doc.put("quantityInvoiced", i.quantityInvoiced());
        doc.put("unitPrice", i.unitPrice().amount());
        doc.put("totalAmount", i.totalAmount().amount());
        doc.put("payableAmount", i.payableAmount() == null ? null : i.payableAmount().amount());
        doc.put("status", i.status().name());
        doc.put("rejectionReason", i.rejectionReason());
        doc.put("dueDate", i.dueDate().toString());
        doc.put("approvedBy", i.approvedBy());
        if (i.payment() != null) {
            doc.put("payment", Map.of(
                    "amount", i.payment().amount().amount(),
                    "paidDate", i.payment().paidDate().toString(),
                    "confirmedBy", i.payment().confirmedBy()));
        }
        List<Map<String, Object>> history = i.history().stream().map(h -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("from", h.fromStatus() == null ? null : h.fromStatus().name());
            entry.put("to", h.toStatus().name());
            entry.put("by", h.changedBy());
            entry.put("at", h.changedAt().toString());
            entry.put("comment", h.comment());
            return entry;
        }).toList();
        doc.put("history", history);
        return doc;
    }
}
