package itmo.is.lab3.cache;

import itmo.is.lab3.persistence.JpaManager;
import org.hibernate.stat.Statistics;

import javax.annotation.Priority;
import javax.inject.Inject;
import javax.interceptor.AroundInvoke;
import javax.interceptor.Interceptor;
import javax.interceptor.InvocationContext;
import java.util.logging.Logger;

@Interceptor
@LogCacheStats
@Priority(Interceptor.Priority.APPLICATION)
public class CacheStatsInterceptor {

    private static final Logger LOG = Logger.getLogger(CacheStatsInterceptor.class.getName());

    @Inject private CacheStatsConfig config;
    @Inject private JpaManager jpa;

    @AroundInvoke
    public Object intercept(InvocationContext ctx) throws Exception {
        if (!config.isLoggingEnabled()) {
            return ctx.proceed();
        }
        Statistics stats = jpa.getStatistics();
        long hitsBefore = stats.getSecondLevelCacheHitCount();
        long missesBefore = stats.getSecondLevelCacheMissCount();
        long putsBefore = stats.getSecondLevelCachePutCount();

        try {
            return ctx.proceed();
        } finally {
            long dh = stats.getSecondLevelCacheHitCount() - hitsBefore;
            long dm = stats.getSecondLevelCacheMissCount() - missesBefore;
            long dp = stats.getSecondLevelCachePutCount() - putsBefore;
            LOG.info(String.format(
                    "[L2 CACHE] %s.%s | delta: hits=%d, misses=%d, puts=%d | total: hits=%d, misses=%d, puts=%d",
                    ctx.getTarget().getClass().getSimpleName(),
                    ctx.getMethod().getName(),
                    dh, dm, dp,
                    stats.getSecondLevelCacheHitCount(),
                    stats.getSecondLevelCacheMissCount(),
                    stats.getSecondLevelCachePutCount()));
        }
    }
}