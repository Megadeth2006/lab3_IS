package itmo.is.lab3.api;

import itmo.is.lab3.dto.ImportHistoryDto;
import itmo.is.lab3.exception.AppException;
import itmo.is.lab3.model.AppUser;
import itmo.is.lab3.model.ImportHistory;
import itmo.is.lab3.service.AuthService;
import itmo.is.lab3.service.ImportHistoryService;
import itmo.is.lab3.storage.MinioStorageService;

import javax.inject.Inject;
import javax.ws.rs.*;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Path("/import-history")
@Produces(MediaType.APPLICATION_JSON)
public class ImportHistoryResource {

    @Inject private ImportHistoryService historyService;
    @Inject private AuthService authService;
    @Inject private MinioStorageService minio;

    @GET
    public List<ImportHistoryDto> getHistory(@HeaderParam("Authorization") String authHeader) {
        AppUser user = authService.authenticate(authHeader);
        return historyService.getHistory(user);
    }

    @GET
    @Path("/{id}/file")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public Response downloadFile(@PathParam("id") Long id, @HeaderParam("Authorization") String authHeader) {
        AppUser user = authService.authenticate(authHeader);
        ImportHistory h = historyService.getHistoryForDownload(id, user);
        try {
            byte[] bytes = minio.download(h.getObjectKey());
            String fileName = h.getFileName() != null ? h.getFileName() : ("import-" + id + ".json");
            String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
            return Response.ok(bytes, "application/json")
                    .header("Content-Disposition", "attachment; filename=\"" + fileName + "\"; filename*=UTF-8''" + encoded)
                    .build();
        } catch (Exception e) {
            throw new AppException(Response.Status.SERVICE_UNAVAILABLE, "Ошибка скачивания файла из MinIO: " + e.getMessage());
        }
    }
}