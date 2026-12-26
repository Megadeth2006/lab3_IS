package itmo.is.lab3.persistence;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import itmo.is.lab3.service.ChaosConfig;
import itmo.is.lab3.service.IsolationConfig;
import itmo.is.lab3.service.IsolationLevel;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import javax.persistence.EntityManager;
import javax.persistence.EntityManagerFactory;
import javax.persistence.Persistence;
import javax.persistence.PersistenceException;
import java.sql.Statement;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

@ApplicationScoped
public class JpaManager {

    private HikariDataSource dataSource;
    private EntityManagerFactory emf;
    private final ThreadLocal<Deque<EntityManager>> emStack = ThreadLocal.withInitial(ArrayDeque::new);

    @Inject private IsolationConfig isolationConfig;
    @Inject private ChaosConfig chaosConfig;

    @PostConstruct
    public void init() {
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(envOrDefault("DB_URL", "jdbc:postgresql://pg:5432/studs"));
        cfg.setUsername(envOrDefault("DB_USER", "s465635"));
        cfg.setPassword(envOrDefault("DB_PASSWORD", "change"));
        cfg.setDriverClassName("org.postgresql.Driver");
        cfg.setPoolName("WorkerHikariPool");

        // Параметры пула HikariCP
        cfg.setMaximumPoolSize(20);
        cfg.setMinimumIdle(4);
        cfg.setConnectionTimeout(10_000);
        cfg.setValidationTimeout(5_000);
        cfg.setIdleTimeout(300_000);
        cfg.setMaxLifetime(1_800_000);
        cfg.setLeakDetectionThreshold(30_000);
        cfg.setAutoCommit(false);

        this.dataSource = new HikariDataSource(cfg);

        Map<String, Object> props = new HashMap<>();
        props.put("hibernate.connection.datasource", this.dataSource);
        this.emf = Persistence.createEntityManagerFactory("WorkerPU", props);
    }

    @PreDestroy
    public void destroy() {
        if (emf != null && emf.isOpen()) emf.close();
        if (dataSource != null && !dataSource.isClosed()) dataSource.close();
    }

    public EntityManager em() {
        EntityManager current = emStack.get().peek();
        if (current == null) {
            throw new IllegalStateException("Нет активного EntityManager (вызовите inRead / inTx)");
        }
        return current;
    }

    public <T> T inRead(Supplier<T> action) {
        checkDbAvailable();
        Deque<EntityManager> stack = emStack.get();
        if (!stack.isEmpty()) return action.get();

        EntityManager em = emf.createEntityManager();
        stack.push(em);
        try {
            em.getTransaction().begin();
            T res = action.get();
            em.getTransaction().commit();
            return res;
        } catch (RuntimeException e) {
            rollbackQuietly(em);
            throw e;
        } finally {
            stack.pop();
            em.close();
        }
    }

    public <T> T inTxCurrentIsolation(Supplier<T> action) {
        return inTx(isolationConfig.getCurrentLevel(), action);
    }

    public <T> T inTx(IsolationLevel level, Supplier<T> action) {
        checkDbAvailable();
        Deque<EntityManager> stack = emStack.get();
        if (!stack.isEmpty()) return action.get(); // REQUIRED
        return runFreshTx(level, action);
    }

    public <T> T inNewTx(Supplier<T> action) {
        checkDbAvailable();
        return runFreshTx(IsolationLevel.READ_COMMITTED, action); // REQUIRES_NEW
    }

    public void runVoidTx(IsolationLevel level, Runnable action) {
        inTx(level, () -> { action.run(); return null; });
    }

    // Ручное управление для 2PC (фаза 1: begin/flush, фаза 2: commit/rollback)
    public EntityManager openManualTx(IsolationLevel level) {
        checkDbAvailable();
        EntityManager em = emf.createEntityManager();
        emStack.get().push(em);
        try {
            em.getTransaction().begin();
            applyIsolation(em, level);
            return em;
        } catch (RuntimeException e) {
            rollbackQuietly(em);
            emStack.get().pop();
            em.close();
            throw e;
        }
    }

    public void commitManualTx(EntityManager em) {
        checkDbAvailable();
        em.getTransaction().commit();
    }

    public void rollbackAndCloseManualTx(EntityManager em) {
        try {
            rollbackQuietly(em);
        } finally {
            Deque<EntityManager> stack = emStack.get();
            if (!stack.isEmpty() && stack.peek() == em) stack.pop();
            if (em.isOpen()) em.close();
        }
    }

    public void closeManualTx(EntityManager em) {
        Deque<EntityManager> stack = emStack.get();
        if (!stack.isEmpty() && stack.peek() == em) stack.pop();
        if (em.isOpen()) em.close();
    }

    private <T> T runFreshTx(IsolationLevel level, Supplier<T> action) {
        EntityManager em = emf.createEntityManager();
        Deque<EntityManager> stack = emStack.get();
        stack.push(em);
        try {
            em.getTransaction().begin();
            applyIsolation(em, level);
            T res = action.get();
            em.getTransaction().commit();
            return res;
        } catch (RuntimeException e) {
            rollbackQuietly(em);
            throw e;
        } finally {
            stack.pop();
            em.close();
        }
    }

    private void applyIsolation(EntityManager em, IsolationLevel level) {
        em.unwrap(Session.class).doWork(conn -> {
            try (Statement st = conn.createStatement()) {
                st.execute("SET TRANSACTION ISOLATION LEVEL " + level.getSql());
            }
        });
    }

    private void rollbackQuietly(EntityManager em) {
        try {
            if (em != null && em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
        } catch (Exception ignored) {}
    }

    private void checkDbAvailable() {
        if (chaosConfig.isDbDown()) {
            throw new PersistenceException("Имитация отказа БД: соединение с PostgreSQL недоступно");
        }
    }

    public Statistics getStatistics() {
        return emf.unwrap(SessionFactory.class).getStatistics();
    }

    public void evictL2Cache() {
        emf.getCache().evictAll();
    }

    private static String envOrDefault(String key, String def) {
        String v = System.getenv(key);
        return (v != null && !v.isBlank()) ? v : def;
    }
}