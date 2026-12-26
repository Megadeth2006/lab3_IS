package itmo.is.lab3.cache;

import javax.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class CacheStatsConfig {
    private volatile boolean loggingEnabled = true;

    public boolean isLoggingEnabled() { return loggingEnabled; }
    public void setLoggingEnabled(boolean loggingEnabled) { this.loggingEnabled = loggingEnabled; }
}