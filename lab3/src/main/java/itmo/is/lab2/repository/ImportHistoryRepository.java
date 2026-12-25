package itmo.is.lab3.repository;

import itmo.is.lab3.model.ImportHistory;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.util.List;

@Stateless
public class ImportHistoryRepository {
    @PersistenceContext(unitName = "WorkerPU")
    private EntityManager em;

    public ImportHistory save(ImportHistory h) { em.persist(h); return h; }

    public List<ImportHistory> findAll() {
        return em.createQuery("SELECT h FROM ImportHistory h ORDER BY h.id DESC", ImportHistory.class).getResultList();
    }

    public List<ImportHistory> findByUserId(Long userId) {
        return em.createQuery("SELECT h FROM ImportHistory h WHERE h.user.id = :uid ORDER BY h.id DESC", ImportHistory.class)
                .setParameter("uid", userId)
                .getResultList();
    }
}