package lsit.invoices.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import lsit.invoices.core.model.Supplier;
import lsit.invoices.core.repository.SupplierRepository;

@Repository
public class JdbcSupplierRepository implements SupplierRepository {

    private final JdbcClient jdbc;

    public JdbcSupplierRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Supplier save(Supplier s) {
        jdbc.sql("""
                INSERT INTO supplier (id, name, contact_email, gitlab_user_id)
                VALUES (:id, :name, :email, :gitlab)
                ON CONFLICT (id) DO UPDATE
                   SET name = EXCLUDED.name, contact_email = EXCLUDED.contact_email, gitlab_user_id = EXCLUDED.gitlab_user_id
                """)
                .param("id", s.id())
                .param("name", s.name())
                .param("email", s.contactEmail())
                .param("gitlab", s.gitlabUserId())
                .update();
        return s;
    }

    @Override
    public Optional<Supplier> findById(UUID id) {
        return jdbc.sql("SELECT * FROM supplier WHERE id = :id").param("id", id).query(this::map).optional();
    }

    @Override
    public Optional<Supplier> findByGitlabUserId(String gitlabUserId) {
        if (gitlabUserId == null) {
            return Optional.empty();
        }
        return jdbc.sql("SELECT * FROM supplier WHERE gitlab_user_id = :g").param("g", gitlabUserId).query(this::map).optional();
    }

    @Override
    public List<Supplier> findAll() {
        return jdbc.sql("SELECT * FROM supplier ORDER BY name").query(this::map).list();
    }

    private Supplier map(ResultSet rs, int row) throws SQLException {
        return new Supplier(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getString("contact_email"), rs.getString("gitlab_user_id"));
    }
}
