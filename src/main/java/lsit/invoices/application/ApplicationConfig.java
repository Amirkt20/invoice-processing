package lsit.invoices.application;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import lsit.invoices.core.service.InvoiceMatchingService;

/** Makes the plain core classes available to Spring. */
@Configuration
public class ApplicationConfig {

    @Bean
    public InvoiceMatchingService invoiceMatchingService() {
        return new InvoiceMatchingService();
    }

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
