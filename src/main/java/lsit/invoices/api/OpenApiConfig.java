package lsit.invoices.api;

import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import lsit.invoices.application.CurrentUser;

@Configuration
public class OpenApiConfig {

    static {
        // CurrentUser is filled from the login, it is not a request parameter
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(CurrentUser.class);
    }

    @Bean
    public OpenAPI invoiceApi() {
        return new OpenAPI().info(new Info()
                .title("Invoice Processing API")
                .version("1.0")
                .description("""
                        Suppliers submit invoices; the system checks them against the purchase order and the delivery \
                        (three-way match), approves and pays invoices up to the approval limit by itself, and people only \
                        handle mismatches (AP Clerk) and large amounts (Finance Manager).

                        Log in first by opening /oauth2/authorization/gitlab in this browser, then use "Try it out". \
                        Errors always have the form {status, code, message, timestamp}."""));
    }
}
