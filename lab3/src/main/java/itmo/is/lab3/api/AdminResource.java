package itmo.is.lab3.api;

import itmo.is.lab3.cache.CacheStatsConfig;
import itmo.is.lab3.exception.AppException;
import itmo.is.lab3.model.AppUser;
import itmo.is.lab3.model.UserRole;
import itmo.is.lab3.persistence.JpaManager;
import itmo.is.lab3.service.AuthService;
import itmo.is.lab3.service.ChaosConfig;
import org.hibernate.stat.Statistics;

import javax.inject.Inject;
import javax.ws.rs.*;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response.Status;
import java.util.HashMap;
import java.util.Map;

@Path("/admin")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AdminResource {

    @Inject private AuthService authService;
    @Inject private CacheStatsConfig cacheStatsConfig;
    @Inject private ChaosConfig chaosConfig;
    @Inject private JpaManager jpa;

    @GET @Path("/cache-stats")
    public Map<String, Object> getCacheStats(@HeaderParam("Authorization") String auth) {
        authService.authenticate(auth);
        Statistics s = jpa.getStatistics();
        long hits = s.getSecondLevelCacheHitCount();
        long misses = s.getSecondLevelCacheMissCount();
        long total = hits + misses;
        Map<String, Object> m = new HashMap<>();
        m.put("loggingEnabled", cacheStatsConfig.isLoggingEnabled());
        m.put("hits", hits);
        m.put("misses", misses);
        m.put("puts", s.getSecondLevelCachePutCount());
        m.put("hitRatio", total > 0 ? Math.round((hits * 10000.0) / total) / 100.0 : 0.0);
        return m;
    }

    @POST @Path("/cache-stats")
    public Map<String, Object> setCacheLogging(
            @QueryParam("enabled") boolean enabled,
            @HeaderParam("Authorization") String auth) {
        requireAdmin(auth);
        cacheStatsConfig.setLoggingEnabled(enabled);
        return getCacheStats(auth);
    }

    @POST @Path("/cache-stats/reset")
    public Map<String, Object> resetCacheStats(@HeaderParam("Authorization") String auth) {
        requireAdmin(auth);
        jpa.getStatistics().clear();
        return getCacheStats(auth);
    }

    @POST @Path("/cache-stats/evict")
    public Map<String, Object> evictCache(@HeaderParam("Authorization") String auth) {
        requireAdmin(auth);
        jpa.evictL2Cache();
        return getCacheStats(auth);
    }

    @GET @Path("/chaos")
    public Map<String, Object> getChaos(@HeaderParam("Authorization") String auth) {
        requireAdmin(auth);
        return Map.of("dbDown", chaosConfig.isDbDown(), "failBetweenSources", chaosConfig.isFailBetweenSources());
    }

    @POST @Path("/chaos")
    public Map<String, Object> setChaos(
            @QueryParam("dbDown") Boolean dbDown,
            @QueryParam("failBetweenSources") Boolean failBetween,
            @HeaderParam("Authorization") String auth) {
        requireAdmin(auth);
        if (dbDown != null) chaosConfig.setDbDown(dbDown);
        if (failBetween != null) chaosConfig.setFailBetweenSources(failBetween);
        return Map.of("dbDown", chaosConfig.isDbDown(), "failBetweenSources", chaosConfig.isFailBetweenSources());
    }

    private void requireAdmin(String auth) {
        AppUser u = authService.authenticate(auth);
        if (u.getRole() != UserRole.ADMIN) {
            throw new AppException(Status.FORBIDDEN, "Доступно только администратору");
        }
    }
}