package itmo.is.lab3.api;

import itmo.is.lab3.dto.ErrorResponse;
import itmo.is.lab3.dto.ImportHistoryDto;
import itmo.is.lab3.exception.AppException;
import itmo.is.lab3.exception.GlobalExceptionMapper;
import itmo.is.lab3.model.AppUser;
import itmo.is.lab3.service.AuthService;
import itmo.is.lab3.service.TwoPhaseImportCoordinator;
import itmo.is.lab3.websocket.UpdatesWebSocket;

import javax.inject.Inject;
import javax.json.bind.Jsonb;
import javax.json.bind.JsonbBuilder;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;
import java.io.IOException;
import java.util.Collections;

@WebServlet("/import-file")
@MultipartConfig(maxFileSize = 10 * 1024 * 1024, maxRequestSize = 12 * 1024 * 1024)
public class ImportServlet extends HttpServlet {

    @Inject private AuthService authService;
    @Inject private TwoPhaseImportCoordinator coordinator;

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        AppUser user;
        try {
            user = authService.authenticate(req.getHeader("Authorization"));
        } catch (AppException e) {
            writeJson(resp, HttpServletResponse.SC_UNAUTHORIZED, new ErrorResponse(e.getMessage(), Collections.emptyList()));
            return;
        }

        try {
            Part filePart = req.getPart("file");
            if (filePart == null || filePart.getSize() == 0) {
                throw new AppException(javax.ws.rs.core.Response.Status.BAD_REQUEST, "Файл не прикреплён или пуст");
            }
            byte[] fileBytes = filePart.getInputStream().readAllBytes();
            String rawFileName = filePart.getSubmittedFileName();
            boolean failBetween = "true".equalsIgnoreCase(req.getParameter("failBetween"));

            ImportHistoryDto history = coordinator.executeImport(user, rawFileName, fileBytes, failBetween);
            UpdatesWebSocket.broadcast("workers");
            writeJson(resp, HttpServletResponse.SC_OK, history);

        } catch (Exception e) {
            int status = HttpServletResponse.SC_BAD_REQUEST;
            Throwable root = GlobalExceptionMapper.unwrap(e);
            String message = root.getMessage() != null ? root.getMessage() : "Ошибка импорта файла";

            if (GlobalExceptionMapper.isSerializationFailure(e)) {
                status = HttpServletResponse.SC_CONFLICT;
                message = "Конфликт параллельного импорта (SQLSTATE 40001), повторите операцию";
            } else if (message.contains("отказ БД")) {
                status = HttpServletResponse.SC_SERVICE_UNAVAILABLE;
            } else if (root instanceof AppException) {
                status = ((AppException) root).getStatus().getStatusCode();
            }

            UpdatesWebSocket.broadcast("import");
            writeJson(resp, status, new ErrorResponse(message, Collections.emptyList()));
        }
    }

    private void writeJson(HttpServletResponse resp, int status, Object body) throws IOException {
        resp.setStatus(status);
        try (Jsonb jsonb = JsonbBuilder.create()) {
            resp.getWriter().write(jsonb.toJson(body));
        } catch (Exception e) {
            resp.getWriter().write("{\"error\":\"JSON serialization error\"}");
        }
    }
}