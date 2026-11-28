package lsit.invoices.core.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import lsit.invoices.core.model.Supplier;

public interface SupplierRepository {

    Supplier save(Supplier supplier);

    Optional<Supplier> findById(UUID id);

    Optional<Supplier> findByGitlabUserId(String gitlabUserId);

    List<Supplier> findAll();
}
