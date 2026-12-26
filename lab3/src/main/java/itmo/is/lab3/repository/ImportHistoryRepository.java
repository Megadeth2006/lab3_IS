package itmo.is.lab3.repository;

import itmo.is.lab3.model.ImportHistory;
import itmo.is.lab3.persistence.JpaManager;

import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import java.util.List;

@ApplicationScoped
public class ImportHistoryRepository {
    @Inject private JpaManager jpa;

    public ImportHistory findById(Long id) { return jpa.em().find(ImportHistory.class, id); }

    public ImportHistory save(ImportHistory h) { jpa.em().persist(h); return h; }

    public List<ImportHistory> findAll() {
        return jpa.em().createQuery("SELECT h FROM ImportHistory h ORDER BY h.id DESC", ImportHistory.class).getResultList();
    }

    public List<ImportHistory> findByUserId(Long userId) {
        return jpa.em().createQuery("SELECT h FROM ImportHistory h WHERE h.user.id = :uid ORDER BY h.id DESC", ImportHistory.class)
                .setParameter("uid", userId)
                .getResultList();
    }
}