package lsit.invoices.application;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lsit.invoices.core.exception.InvalidInputException;
import lsit.invoices.core.exception.NotAllowedException;
import lsit.invoices.core.exception.NotFoundException;
import lsit.invoices.core.model.Supplier;
import lsit.invoices.core.repository.SupplierRepository;

@Service
@Transactional
public class SupplierService {

    private final SupplierRepository suppliers;

    public SupplierService(SupplierRepository suppliers) {
        this.suppliers = suppliers;
    }

    public Supplier create(String name, String contactEmail, String gitlabUserId) {
        requireFreeGitlabUser(gitlabUserId, null);
        return suppliers.save(new Supplier(UUID.randomUUID(), name.trim(), contactEmail, blankToNull(gitlabUserId)));
    }

    /** Links (or unlinks, with null) the GitLab account that acts for this supplier company. */
    public Supplier linkGitlabUser(UUID supplierId, String gitlabUserId) {
        Supplier supplier = suppliers.findById(supplierId).orElseThrow(() -> new NotFoundException("Supplier", supplierId));
        requireFreeGitlabUser(gitlabUserId, supplierId);
        return suppliers.save(supplier.withGitlabUserId(blankToNull(gitlabUserId)));
    }

    @Transactional(readOnly = true)
    public List<Supplier> list() {
        return suppliers.findAll();
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> namesById() {
        return suppliers.findAll().stream().collect(Collectors.toMap(Supplier::id, Supplier::name));
    }

    @Transactional(readOnly = true)
    public Optional<Supplier> findFor(CurrentUser user) {
        return suppliers.findByGitlabUserId(user.gitlabSubject());
    }

    /** The supplier company of a supplier user. A supplier login without a company may not do anything. */
    @Transactional(readOnly = true)
    public Supplier requireSupplierOf(CurrentUser user) {
        return findFor(user).orElseThrow(() -> new NotAllowedException(
                "Your GitLab account (sub " + user.gitlabSubject() + ") is not linked to a supplier company. "
                        + "Ask the AP Clerk to link it."));
    }

    private void requireFreeGitlabUser(String gitlabUserId, UUID ownSupplierId) {
        String id = blankToNull(gitlabUserId);
        if (id == null) {
            return;
        }
        suppliers.findByGitlabUserId(id)
                .filter(other -> !other.id().equals(ownSupplierId))
                .ifPresent(other -> {
                    throw new InvalidInputException("This GitLab user is already linked to supplier " + other.name());
                });
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
