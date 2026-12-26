package itmo.is.lab3.repository;

import itmo.is.lab3.model.*;
import itmo.is.lab3.persistence.JpaManager;

import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.util.List;

@ApplicationScoped
public class AuxiliaryRepository {

    @Inject
    private JpaManager jpa;


    public List<Location> findAllLocations() {
        return jpa.em().createQuery("SELECT l FROM Location l ORDER BY l.id DESC", Location.class).getResultList();
    }
    public Location findLocation(Long id) { return jpa.em().find(Location.class, id); }
    public Location saveLocation(Location l) { jpa.em().persist(l); return l; }
    public Location updateLocation(Location l) { return jpa.em().merge(l); }
    public void deleteLocation(Location l) { jpa.em().remove(jpa.em().contains(l) ? l : jpa.em().merge(l)); }
    public long countAddressesByLocation(Long locId) {
        return jpa.em().createQuery("SELECT COUNT(a) FROM Address a WHERE a.town.id = :id", Long.class)
                .setParameter("id", locId).getSingleResult();
    }
    public long countPersonsByLocation(Long locId) {
        return jpa.em().createQuery("SELECT COUNT(p) FROM Person p WHERE p.location.id = :id", Long.class)
                .setParameter("id", locId).getSingleResult();
    }


    public List<Address> findAllAddresses() {
        return jpa.em().createQuery("SELECT a FROM Address a ORDER BY a.id DESC", Address.class).getResultList();
    }
    public Address findAddress(Long id) { return jpa.em().find(Address.class, id); }
    public Address saveAddress(Address a) { jpa.em().persist(a); return a; }
    public Address updateAddress(Address a) { return jpa.em().merge(a); }
    public void deleteAddress(Address a) { jpa.em().remove(jpa.em().contains(a) ? a : jpa.em().merge(a)); }
    public long countOrganizationsByAddress(Long addrId) {
        return jpa.em().createQuery(
                        "SELECT COUNT(o) FROM Organization o WHERE o.officialAddress.id = :id OR o.postalAddress.id = :id", Long.class)
                .setParameter("id", addrId).getSingleResult();
    }


    public List<Coordinates> findAllCoordinates() {
        return jpa.em().createQuery("SELECT c FROM Coordinates c ORDER BY c.id DESC", Coordinates.class).getResultList();
    }
    public Coordinates findCoordinates(Long id) { return jpa.em().find(Coordinates.class, id); }
    public Coordinates saveCoordinates(Coordinates c) { jpa.em().persist(c); return c; }
    public Coordinates updateCoordinates(Coordinates c) { return jpa.em().merge(c); }
    public void deleteCoordinates(Coordinates c) { jpa.em().remove(jpa.em().contains(c) ? c : jpa.em().merge(c)); }
    public long countWorkersByCoordinates(Long coordId) {
        return jpa.em().createQuery("SELECT COUNT(w) FROM Worker w WHERE w.coordinates.id = :id", Long.class)
                .setParameter("id", coordId).getSingleResult();
    }


    public List<Organization> findAllOrganizations() {
        return jpa.em().createQuery("SELECT o FROM Organization o ORDER BY o.id DESC", Organization.class).getResultList();
    }
    public Organization findOrganization(Long id) { return jpa.em().find(Organization.class, id); }
    public Organization saveOrganization(Organization o) { jpa.em().persist(o); return o; }
    public Organization updateOrganization(Organization o) { return jpa.em().merge(o); }
    public void deleteOrganization(Organization o) { jpa.em().remove(jpa.em().contains(o) ? o : jpa.em().merge(o)); }
    public long countWorkersByOrganization(Long orgId) {
        return jpa.em().createQuery("SELECT COUNT(w) FROM Worker w WHERE w.organization.id = :id", Long.class)
                .setParameter("id", orgId).getSingleResult();
    }


    public List<Person> findAllPersons() {
        return jpa.em().createQuery("SELECT p FROM Person p ORDER BY p.id DESC", Person.class).getResultList();
    }
    public Person findPerson(Long id) { return jpa.em().find(Person.class, id); }
    public Person savePerson(Person p) { jpa.em().persist(p); return p; }
    public Person updatePerson(Person p) { return jpa.em().merge(p); }
    public void deletePerson(Person p) { jpa.em().remove(jpa.em().contains(p) ? p : jpa.em().merge(p)); }
    public long countWorkersByPerson(Long personId) {
        return jpa.em().createQuery("SELECT COUNT(w) FROM Worker w WHERE w.person.id = :id", Long.class)
                .setParameter("id", personId).getSingleResult();
    }

    public boolean existsOrgByFullNameAndType(String fullName, OrganizationType type) {
        Long cnt = jpa.em().createQuery(
                        "SELECT COUNT(o) FROM Organization o WHERE LOWER(o.fullName) = LOWER(:fn) AND o.type = :type",
                        Long.class)
                .setParameter("fn", fullName)
                .setParameter("type", type)
                .getSingleResult();
        return cnt > 0;
    }

    public boolean existsOrgByFullNameAndTypeAndIdNot(String fullName, OrganizationType type, Long id) {
        Long cnt = jpa.em().createQuery(
                        "SELECT COUNT(o) FROM Organization o WHERE LOWER(o.fullName) = LOWER(:fn) AND o.type = :type AND o.id <> :id",
                        Long.class)
                .setParameter("fn", fullName)
                .setParameter("type", type)
                .setParameter("id", id)
                .getSingleResult();
        return cnt > 0;
    }

    public boolean existsCoordinates(float x, Float y) {
        Long cnt = jpa.em().createQuery(
                        "SELECT COUNT(c) FROM Coordinates c WHERE c.x = :x AND c.y = :y",
                        Long.class)
                .setParameter("x", x)
                .setParameter("y", y)
                .getSingleResult();
        return cnt > 0;
    }

    public boolean existsCoordinatesAndIdNot(float x, Float y, Long id) {
        Long cnt = jpa.em().createQuery(
                        "SELECT COUNT(c) FROM Coordinates c WHERE c.x = :x AND c.y = :y AND c.id <> :id",
                        Long.class)
                .setParameter("x", x)
                .setParameter("y", y)
                .setParameter("id", id)
                .getSingleResult();
        return cnt > 0;
    }

    public boolean existsLocation(long x, float y, Float z) {
        Long cnt = jpa.em().createQuery(
                        "SELECT COUNT(l) FROM Location l WHERE l.x = :x AND l.y = :y AND l.z = :z",
                        Long.class)
                .setParameter("x", x)
                .setParameter("y", y)
                .setParameter("z", z)
                .getSingleResult();
        return cnt > 0;
    }

    public boolean existsLocationAndIdNot(long x, float y, Float z, Long id) {
        Long cnt = jpa.em().createQuery(
                        "SELECT COUNT(l) FROM Location l WHERE l.x = :x AND l.y = :y AND l.z = :z AND l.id <> :id",
                        Long.class)
                .setParameter("x", x)
                .setParameter("y", y)
                .setParameter("z", z)
                .setParameter("id", id)
                .getSingleResult();
        return cnt > 0;
    }

    public boolean existsAddress(String zipCode, Long townId) {
        Long cnt = jpa.em().createQuery(
                        "SELECT COUNT(a) FROM Address a WHERE LOWER(a.zipCode) = LOWER(:zip) AND a.town.id = :townId",
                        Long.class)
                .setParameter("zip", zipCode)
                .setParameter("townId", townId)
                .getSingleResult();
        return cnt > 0;
    }

    public boolean existsAddressAndIdNot(String zipCode, Long townId, Long id) {
        Long cnt = jpa.em().createQuery(
                        "SELECT COUNT(a) FROM Address a WHERE LOWER(a.zipCode) = LOWER(:zip) AND a.town.id = :townId AND a.id <> :id",
                        Long.class)
                .setParameter("zip", zipCode)
                .setParameter("townId", townId)
                .setParameter("id", id)
                .getSingleResult();
        return cnt > 0;
    }

    public boolean existsOrganizationByFullNameAndIdNot(String fullName, Long id) {
        Long cnt = jpa.em().createQuery("SELECT COUNT(o) FROM Organization o WHERE LOWER(o.fullName) = LOWER(:fn) AND o.id <> :id", Long.class)
                .setParameter("fn", fullName).setParameter("id", id).getSingleResult();
        return cnt > 0;
    }
}