package itmo.is.lab3.service;

import itmo.is.lab3.dto.ImportHistoryDto;
import itmo.is.lab3.exception.AppException;
import itmo.is.lab3.model.AppUser;
import itmo.is.lab3.persistence.JpaManager;
import itmo.is.lab3.storage.MinioStorageService;

import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import javax.persistence.EntityManager;
import javax.ws.rs.core.Response.Status;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

@ApplicationScoped
public class TwoPhaseImportCoordinator {

    private static final Logger LOG = Logger.getLogger(TwoPhaseImportCoordinator.class.getName());

    @Inject private JpaManager jpa;
    @Inject private IsolationConfig isolationConfig;
    @Inject private ChaosConfig chaosConfig;
    @Inject private ImportService importService;
    @Inject private ImportHistoryService historyService;
    @Inject private MinioStorageService minio;

    public ImportHistoryDto executeImport(AppUser user, String rawFileName, byte[] fileBytes, boolean forceFailBetween) {
        String txId = UUID.randomUUID().toString();
        String safeFileName = sanitizeFileName(rawFileName);
        String finalKey = "imports/" + txId + "-" + safeFileName;
        String stagingKey = null;
        EntityManager em = null;
        boolean dbCommitted = false;
        List<Long> createdWorkerIds = null;

        try {
            String jsonContent = new String(fileBytes, StandardCharsets.UTF_8);

            // ========== ФАЗА 1 (PREPARE): Подготовка БД (без commit) ==========
            em = jpa.openManualTx(isolationConfig.getCurrentLevel());
            createdWorkerIds = importService.prepareImportInCurrentTx(jsonContent);
            em.flush(); // БД проверила ограничения, но ещё НЕ зафиксировала!

            // ========== Симуляция ошибки бизнес-логики между БД и MinIO (Демо №3) ==========
            if (forceFailBetween || chaosConfig.isFailBetweenSources()) {
                throw new RuntimeException("Симуляция ошибки бизнес-логики (RuntimeException) между БД и MinIO");
            }

            // ========== ФАЗА 1 (PREPARE): Загрузка файла во временную папку MinIO (tmp/) ==========
            stagingKey = minio.uploadStaging(txId, safeFileName, fileBytes, "application/json");

            // ========== ФАЗА 2A (COMMIT): Фиксация транзакции БД ==========
            jpa.commitManualTx(em);
            dbCommitted = true;
            jpa.closeManualTx(em);
            em = null;

            // ========== ФАЗА 2B (COMMIT): Перенос tmp/ -> imports/ в MinIO ==========
            minio.commitFile(stagingKey, finalKey);
            stagingKey = null; // уже перенесён

            // Запись успешного импорта (с именем файла и ключом для скачивания)
            return historyService.recordSuccess(user.getId(), createdWorkerIds.size(), safeFileName, finalKey);

        } catch (Exception e) {
            LOG.warning("[2PC ABORT txId=" + txId + "] " + e.getMessage());

            // Откат БД (если ещё не закоммитили)
            if (em != null) {
                jpa.rollbackAndCloseManualTx(em);
            }

            // Откат MinIO (удаляем временный файл tmp/ или финальный, если успел скопироваться)
            if (stagingKey != null) {
                minio.deleteQuietly(stagingKey);
            }

            // Компенсирующий откат БД (если БД уже успела закоммититься, а MinIO упал в фазе 2B!)
            if (dbCommitted && createdWorkerIds != null && !createdWorkerIds.isEmpty()) {
                compensateDeleteImportedWorkers(createdWorkerIds);
                minio.deleteQuietly(finalKey);
            }

            // Запись FAILED в историю (если БД доступна!)
            try {
                historyService.recordFailure(user.getId(), extractMessage(e), safeFileName);
            } catch (Exception histEx) {
                LOG.warning("БД недоступна — не удалось записать FAILED в import_history: " + histEx.getMessage());
            }

            if (e instanceof AppException) throw (AppException) e;
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    private void compensateDeleteImportedWorkers(List<Long> workerIds) {
        try {
            jpa.runVoidTx(IsolationLevel.REPEATABLE_READ, () -> {
                EntityManager cEm = jpa.em();
                for (Long id : workerIds) {
                    itmo.is.lab3.model.Worker w = cEm.find(itmo.is.lab3.model.Worker.class, id);
                    if (w != null) cEm.remove(w);
                }
            });
            jpa.evictL2Cache();
        } catch (Exception ex) {
            LOG.severe("Ошибка компенсирующего отката БД: " + ex.getMessage());
        }
    }

    private String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) return "import.json";
        String base = name.replace("\\", "/");
        base = base.substring(base.lastIndexOf('/') + 1);
        return base.replaceAll("[^a-zA-Z0-9а-яА-ЯёЁ._-]", "_");
    }

    private String extractMessage(Throwable t) {
        Throwable cur = t;
        while (cur.getCause() != null && cur.getCause() != cur) {
            if (cur instanceof AppException) return cur.getMessage();
            cur = cur.getCause();
        }
        return cur.getMessage() != null ? cur.getMessage() : t.getClass().getSimpleName();
    }
}