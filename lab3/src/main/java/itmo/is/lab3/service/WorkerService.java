package itmo.is.lab3.service;

import itmo.is.lab3.cache.LogCacheStats;
import itmo.is.lab3.dto.PageResponse;
import itmo.is.lab3.dto.RatingGroupDto;
import itmo.is.lab3.dto.WorkerRequest;
import itmo.is.lab3.exception.AppException;
import itmo.is.lab3.model.Worker;
import itmo.is.lab3.persistence.JpaManager;
import itmo.is.lab3.repository.WorkerRepository;

import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import javax.ws.rs.core.Response.Status;
import java.util.List;
import java.util.Map;

@ApplicationScoped
@LogCacheStats
public class WorkerService {

    @Inject private JpaManager jpa;
    @Inject private WorkerRepository workerRepo;
    @Inject private AuxiliaryService auxService;

    public PageResponse<Worker> getWorkers(int page, int size, String sortBy, String sortDir, Map<String, String> filters) {
        int p = Math.max(0, page);
        int s = (size <= 0 || size > 100) ? 10 : size;
        return jpa.inRead(() -> workerRepo.findAll(p, s, sortBy, sortDir, filters));
    }

    public Worker getWorkerById(Long id) {
        return jpa.inRead(() -> {
            Worker w = workerRepo.findById(id);
            if (w == null) throw new AppException(Status.NOT_FOUND, "Сотрудник с ID " + id + " не найден");
            return w;
        });
    }

    public Worker createWorker(WorkerRequest req) {
        return jpa.inTxCurrentIsolation(() -> {
            String trimmedName = req.getName().trim();
            if (workerRepo.existsByComposite(trimmedName, req.getPosition(), req.getOrganizationId())) {
                throw new AppException(Status.CONFLICT,
                        "Сотрудник '" + trimmedName + "' на должности " + req.getPosition() + " в этой организации уже существует");
            }
            Worker w = new Worker();
            applyRequest(w, req);
            return workerRepo.save(w);
        });
    }

    public Worker updateWorker(Long id, WorkerRequest req) {
        return jpa.inTxCurrentIsolation(() -> {
            Worker w = workerRepo.findById(id);
            if (w == null) throw new AppException(Status.NOT_FOUND, "Сотрудник с ID " + id + " не найден");
            String trimmedName = req.getName().trim();
            if (workerRepo.existsByCompositeAndIdNot(trimmedName, req.getPosition(), req.getOrganizationId(), id)) {
                throw new AppException(Status.CONFLICT,
                        "Сотрудник '" + trimmedName + "' на должности " + req.getPosition() + " в этой организации уже существует");
            }
            applyRequest(w, req);
            return workerRepo.update(w);
        });
    }

    public void deleteWorker(Long id) {
        jpa.runVoidTx(IsolationLevel.REPEATABLE_READ, () -> {
            Worker w = workerRepo.findById(id);
            if (w == null) throw new AppException(Status.NOT_FOUND, "Сотрудник с ID " + id + " не найден");
            workerRepo.delete(w);
        });
    }

    private void applyRequest(Worker w, WorkerRequest req) {
        w.setName(req.getName().trim());
        w.setCoordinates(auxService.getCoordinates(req.getCoordinatesId()));
        w.setOrganization(auxService.getOrganization(req.getOrganizationId()));
        w.setSalary(req.getSalary());
        w.setRating(req.getRating());
        w.setPosition(req.getPosition());
        w.setStatus(req.getStatus());
        w.setPerson(auxService.getPerson(req.getPersonId()));
    }

    public List<RatingGroupDto> groupByRating() { return jpa.inRead(workerRepo::groupByRating); }
    public long countByRating(int rating) { return jpa.inRead(() -> workerRepo.countByRating(rating)); }
    public List<Integer> getUniqueRatings() { return jpa.inRead(workerRepo::getUniqueRatings); }

    public void moveWorker(long workerId, long newOrgId) {
        jpa.runVoidTx(IsolationLevel.REPEATABLE_READ, () -> {
            Worker w = workerRepo.findById(workerId);
            if (w == null) throw new AppException(Status.NOT_FOUND, "Сотрудник с ID " + workerId + " не найден");
            if (w.getOrganization().getId().equals(newOrgId)) {
                throw new AppException(Status.BAD_REQUEST, "Сотрудник уже состоит в этой организации");
            }
            auxService.getOrganization(newOrgId);
            workerRepo.moveWorkerToOrganization(workerId, newOrgId);
        });
    }

    public double indexSalary(long workerId, double coeff) {
        if (coeff <= 0) throw new AppException(Status.BAD_REQUEST, "Коэффициент индексации должен быть больше 0");
        return jpa.inTx(IsolationLevel.REPEATABLE_READ, () -> {
            Worker w = workerRepo.findById(workerId);
            if (w == null) throw new AppException(Status.NOT_FOUND, "Сотрудник с ID " + workerId + " не найден");
            return workerRepo.indexWorkerSalary(workerId, coeff);
        });
    }
}