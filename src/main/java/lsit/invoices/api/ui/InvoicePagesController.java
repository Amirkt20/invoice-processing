package lsit.invoices.api.ui;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lsit.invoices.application.CurrentUser;
import lsit.invoices.application.InvoiceService;
import lsit.invoices.application.InvoiceService.ReviewDecision;
import lsit.invoices.application.PurchaseOrderService;
import lsit.invoices.application.SupplierService;
import lsit.invoices.core.exception.DomainException;
import lsit.invoices.core.model.Invoice;
import lsit.invoices.core.model.InvoiceStatus;
import lsit.invoices.core.model.Money;
import lsit.invoices.core.model.Role;

/**
 * Small server rendered interface on top of the same use cases as the REST API.
 * Buttons are only shown to the role that may use them; the services check again anyway.
 */
@Controller
@Hidden
@RequestMapping("/ui")
public class InvoicePagesController {

    private final InvoiceService invoices;
    private final PurchaseOrderService orders;
    private final SupplierService suppliers;

    public InvoicePagesController(InvoiceService invoices, PurchaseOrderService orders, SupplierService suppliers) {
        this.invoices = invoices;
        this.orders = orders;
        this.suppliers = suppliers;
    }

    @GetMapping("/invoices")
    public String list(@RequestParam(required = false) InvoiceStatus status, @RequestParam(defaultValue = "0") int page,
                       CurrentUser user, Model model) {
        addUser(model, user);
        if (user.roles().isEmpty()) {
            return "no-role";
        }
        model.addAttribute("invoices", invoices.list(status, page, 50, user));
        model.addAttribute("names", suppliers.namesById());
        model.addAttribute("status", status);
        model.addAttribute("statuses", InvoiceStatus.values());
        model.addAttribute("page", page);
        return "invoices";
    }

    @GetMapping("/invoices/new")
    @PreAuthorize("hasRole('SUPPLIER')")
    public String newInvoice(CurrentUser user, Model model) {
        addUser(model, user);
        model.addAttribute("orders", orders.list(user));
        model.addAttribute("defaultDueDate", LocalDate.now().plusDays(30));
        return "invoice-new";
    }

    @PostMapping("/invoices")
    @PreAuthorize("hasRole('SUPPLIER')")
    public String submit(@RequestParam String invoiceNumber, @RequestParam UUID purchaseOrderId,
                         @RequestParam int quantityInvoiced, @RequestParam BigDecimal unitPrice,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueDate,
                         CurrentUser user, RedirectAttributes redirect) {
        Invoice invoice = invoices.submit(new InvoiceService.SubmitInvoice(invoiceNumber, purchaseOrderId,
                quantityInvoiced, Money.of(unitPrice), dueDate), user);
        redirect.addFlashAttribute("message", "Invoice submitted. Status: " + invoice.status());
        return "redirect:/ui/invoices/" + invoice.id();
    }

    @GetMapping("/invoices/{id}")
    public String detail(@PathVariable UUID id, CurrentUser user, Model model) {
        addUser(model, user);
        Invoice invoice = invoices.get(id, user);
        boolean large = invoices.policy().needsManager(
                invoice.payableAmount() != null ? invoice.payableAmount() : invoice.totalAmount());
        model.addAttribute("invoice", invoice);
        model.addAttribute("supplierName", suppliers.namesById().get(invoice.supplierId()));
        model.addAttribute("limit", invoices.policy().limit());
        model.addAttribute("canReview", user.has(Role.AP_CLERK) && invoice.status() == InvoiceStatus.MISMATCH);
        model.addAttribute("canDecide", user.has(Role.FINANCE_MANAGER) && invoice.status() == InvoiceStatus.MATCHED && large);
        model.addAttribute("canPay", user.has(Role.FINANCE_MANAGER) && invoice.status() == InvoiceStatus.APPROVED && large);
        return "invoice";
    }

    @PostMapping("/invoices/{id}/review")
    @PreAuthorize("hasRole('AP_CLERK')")
    public String review(@PathVariable UUID id, @RequestParam ReviewDecision decision,
                         @RequestParam(required = false) BigDecimal payableAmount,
                         @RequestParam(required = false) String reason,
                         CurrentUser user, RedirectAttributes redirect) {
        Invoice invoice = invoices.review(id, decision, payableAmount == null ? null : Money.of(payableAmount), reason, user);
        redirect.addFlashAttribute("message", "Review saved. Status: " + invoice.status());
        return "redirect:/ui/invoices/" + id;
    }

    @PostMapping("/invoices/{id}/approve")
    @PreAuthorize("hasRole('FINANCE_MANAGER')")
    public String approve(@PathVariable UUID id, CurrentUser user, RedirectAttributes redirect) {
        invoices.approve(id, user);
        redirect.addFlashAttribute("message", "Invoice approved. Confirm the payment once the money is sent.");
        return "redirect:/ui/invoices/" + id;
    }

    @PostMapping("/invoices/{id}/reject")
    @PreAuthorize("hasRole('FINANCE_MANAGER')")
    public String reject(@PathVariable UUID id, @RequestParam String reason, CurrentUser user, RedirectAttributes redirect) {
        invoices.reject(id, reason, user);
        redirect.addFlashAttribute("message", "Invoice rejected.");
        return "redirect:/ui/invoices/" + id;
    }

    @PostMapping("/invoices/{id}/pay")
    @PreAuthorize("hasRole('FINANCE_MANAGER')")
    public String pay(@PathVariable UUID id, @RequestParam long version, CurrentUser user, RedirectAttributes redirect) {
        invoices.confirmPayment(id, version, user);
        redirect.addFlashAttribute("message", "Payment confirmed.");
        return "redirect:/ui/invoices/" + id;
    }

    /** Business errors go back to the page the user came from, with the message on top. */
    @ExceptionHandler(DomainException.class)
    public String domainError(DomainException e, HttpServletRequest request, RedirectAttributes redirect) {
        redirect.addFlashAttribute("error", e.getMessage());
        String referer = request.getHeader("Referer");
        return "redirect:" + (referer != null && referer.contains("/ui/") ? referer.substring(referer.indexOf("/ui/")) : "/ui/invoices");
    }

    private void addUser(Model model, CurrentUser user) {
        model.addAttribute("user", user);
        model.addAttribute("isSupplier", user.has(Role.SUPPLIER));
        Map<String, Boolean> roles = Map.of(
                "SUPPLIER", user.has(Role.SUPPLIER),
                "AP_CLERK", user.has(Role.AP_CLERK),
                "FINANCE_MANAGER", user.has(Role.FINANCE_MANAGER));
        model.addAttribute("roles", roles);
    }
}
