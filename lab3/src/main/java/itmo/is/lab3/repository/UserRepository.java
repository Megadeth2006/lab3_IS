package itmo.is.lab3.repository;

import itmo.is.lab3.model.AppUser;
import itmo.is.lab3.persistence.JpaManager;

import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import java.util.List;

@ApplicationScoped
public class UserRepository {
    @Inject private JpaManager jpa;

    public AppUser findById(Long id) { return jpa.em().find(AppUser.class, id); }

    public AppUser findByUsername(String username) {
        List<AppUser> list = jpa.em().createQuery("SELECT u FROM AppUser u WHERE u.username = :u", AppUser.class)
                .setParameter("u", username)
                .getResultList();
        return list.isEmpty() ? null : list.get(0);
    }

    public AppUser save(AppUser u) { jpa.em().persist(u); return u; }
    public AppUser update(AppUser u) { return jpa.em().merge(u); }
}