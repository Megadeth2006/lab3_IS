package itmo.is.lab3.service;

import itmo.is.lab3.dto.ImportHistoryDto;
import itmo.is.lab3.exception.AppException;
import itmo.is.lab3.model.AppUser;
import itmo.is.lab3.model.ImportHistory;
import itmo.is.lab3.model.ImportStatus;
import itmo.is.lab3.model.UserRole;
import itmo.is.lab3.persistence.JpaManager;
import itmo.is.lab3.repository.ImportHistoryRepository;
import itmo.is.lab3.repository.UserRepository;

import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import javax.ws.rs.core.Response.Status;
import java.util.List;
import java.util.stream.Collectors;

@ApplicationScoped
public class ImportHistoryService {

    @Inject private JpaManager jpa;
    @Inject private ImportHistoryRepository historyRepo;
    @Inject private UserRepository userRepo;

    // Отдельная новая транзакция (аналог REQUIRES_NEW)
    public ImportHistoryDto recordSuccess(Long userId, int addedCount, String fileName, String objectKey) {
        return jpa.inNewTx(() -> {
            ImportHistory h = new ImportHistory();
            h.setUser(userRepo.findById(userId));
            h.setStatus(ImportStatus.SUCCESS);
            h.setAddedCount(addedCount);
            h.setFileName(fileName);
            h.setObjectKey(objectKey);
            historyRepo.save(h);
            return ImportHistoryDto.from(h);
        });
    }

    // Отдельная новая транзакция (аналог REQUIRES_NEW) — сохраняется даже после отката 2PC!
    public ImportHistoryDto recordFailure(Long userId, String errorMessage, String fileName) {
        final String msg = (errorMessage != null && errorMessage.length() > 1900)
                ? errorMessage.substring(0, 1900)
                : errorMessage;
        return jpa.inNewTx(() -> {
            ImportHistory h = new ImportHistory();
            h.setUser(userRepo.findById(userId));
            h.setStatus(ImportStatus.FAILED);
            h.setAddedCount(null);
            h.setFileName(fileName);
            h.setErrorMessage(msg);
            historyRepo.save(h);
            return ImportHistoryDto.from(h);
        });
    }

    public List<ImportHistoryDto> getHistory(AppUser user) {
        return jpa.inRead(() -> {
            List<ImportHistory> list = (user.getRole() == UserRole.ADMIN)
                    ? historyRepo.findAll()
                    : historyRepo.findByUserId(user.getId());
            return list.stream().map(ImportHistoryDto::from).collect(Collectors.toList());
        });
    }

    public ImportHistory getHistoryForDownload(Long id, AppUser user) {
        return jpa.inRead(() -> {
            ImportHistory h = historyRepo.findById(id);
            if (h == null) {
                throw new AppException(Status.NOT_FOUND, "Запись импорта #" + id + " не найдена");
            }
            if (user.getRole() != UserRole.ADMIN && !h.getUser().getId().equals(user.getId())) {
                throw new AppException(Status.FORBIDDEN, "Нет прав на скачивание чужого файла");
            }
            if (h.getObjectKey() == null || h.getObjectKey().isBlank()) {
                throw new AppException(Status.NOT_FOUND, "Файл для данной операции отсутствует (импорт не был завершён успешно)");
            }
            return h;
        });
    }
}