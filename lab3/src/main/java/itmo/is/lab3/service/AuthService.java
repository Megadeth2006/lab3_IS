package itmo.is.lab3.service;

import itmo.is.lab3.dto.AuthRequest;
import itmo.is.lab3.dto.AuthResponse;
import itmo.is.lab3.exception.AppException;
import itmo.is.lab3.model.AppUser;
import itmo.is.lab3.model.UserRole;
import itmo.is.lab3.persistence.JpaManager;
import itmo.is.lab3.repository.UserRepository;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import javax.ws.rs.core.Response.Status;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

@ApplicationScoped
public class AuthService {

    private static final String SECRET = "lab3-itmo-is-secret-key-42313123";
    @Inject private ChaosConfig chaosConfig;
    @Inject private JpaManager jpa;
    @Inject private UserRepository userRepo;

    public AuthResponse register(AuthRequest req) {
        return jpa.inTx(IsolationLevel.SERIALIZABLE, () -> {
            String uname = req.getUsername().trim();
            if (userRepo.findByUsername(uname) != null) {
                throw new AppException(Status.CONFLICT, "Пользователь '" + uname + "' уже существует");
            }
            AppUser u = new AppUser();
            u.setUsername(uname);
            u.setPasswordHash(sha256(req.getPassword()));
            u.setRole(req.getRole() != null ? req.getRole() : UserRole.USER);
            userRepo.save(u);
            return new AuthResponse(signToken(u), u.getId(), u.getUsername(), u.getRole());
        });
    }

    public AuthResponse login(AuthRequest req) {
        return jpa.inRead(() -> {
            AppUser u = userRepo.findByUsername(req.getUsername().trim());
            if (u == null || !u.getPasswordHash().equals(sha256(req.getPassword()))) {
                throw new AppException(Status.UNAUTHORIZED, "Неверный логин или пароль");
            }
            return new AuthResponse(signToken(u), u.getId(), u.getUsername(), u.getRole());
        });
    }

    public AppUser authenticate(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            throw new AppException(Status.UNAUTHORIZED, "Требуется авторизация");
        }
        if (authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            AppUser tokenUser = parseVerifiedToken(token);
            if (chaosConfig.isDbDown()) {
                return tokenUser; // БД отключена (Демо №2) — доверяем подписи HMAC-токена
            }
            return jpa.inRead(() -> {
                AppUser dbUser = userRepo.findById(tokenUser.getId());
                if (dbUser == null) throw new AppException(Status.UNAUTHORIZED, "Пользователь не найден");
                return dbUser;
            });
        }
        return jpa.inRead(() -> {
            if (authHeader.startsWith("Basic ")) {
                String b64 = authHeader.substring(6).trim();
                String decoded = new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
                int idx = decoded.indexOf(':');
                if (idx <= 0) throw new AppException(Status.UNAUTHORIZED, "Некорректный заголовок Basic Auth");
                String username = decoded.substring(0, idx);
                String password = decoded.substring(idx + 1);
                AppUser u = userRepo.findByUsername(username);
                if (u == null || !u.getPasswordHash().equals(sha256(password))) {
                    throw new AppException(Status.UNAUTHORIZED, "Неверные учётные данные");
                }
                return u;
            }
            throw new AppException(Status.UNAUTHORIZED, "Неподдерживаемый тип авторизации");
        });
    }

    private AppUser parseVerifiedToken(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 2 || !hmac(parts[0]).equals(parts[1])) {
            throw new AppException(Status.UNAUTHORIZED, "Невалидный токен авторизации");
        }
        String payload = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
        String[] fields = payload.split(":");
        AppUser u = new AppUser();
        u.setId(Long.parseLong(fields[0]));
        u.setUsername(fields[1]);
        u.setRole(UserRole.valueOf(fields[2]));
        return u;
    }

    public void ensureDefaultUser(String username, String rawPassword, UserRole role) {
        jpa.runVoidTx(IsolationLevel.SERIALIZABLE, () -> {
            AppUser existing = userRepo.findByUsername(username);
            String expectedHash = sha256(rawPassword);
            if (existing == null) {
                AppUser u = new AppUser();
                u.setUsername(username);
                u.setPasswordHash(expectedHash);
                u.setRole(role);
                userRepo.save(u);
            } else if (!expectedHash.equals(existing.getPasswordHash()) && rawPassword.equals(existing.getPasswordHash())) {
                existing.setPasswordHash(expectedHash);
                userRepo.update(existing);
            }
        });
    }

    private String signToken(AppUser u) {
        String payload = u.getId() + ":" + u.getUsername() + ":" + u.getRole().name();
        String b64Payload = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return b64Payload + "." + hmac(b64Payload);
    }

    private AppUser verifyToken(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 2 || !hmac(parts[0]).equals(parts[1])) {
            throw new AppException(Status.UNAUTHORIZED, "Невалидный токен авторизации");
        }
        String payload = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
        Long userId = Long.parseLong(payload.split(":")[0]);
        AppUser u = userRepo.findById(userId);
        if (u == null) throw new AppException(Status.UNAUTHORIZED, "Пользователь не найден");
        return u;
    }

    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    private static String hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}