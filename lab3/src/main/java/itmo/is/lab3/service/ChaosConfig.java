package itmo.is.lab3.service;

import javax.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class ChaosConfig {
    private volatile boolean dbDown = false;
    private volatile boolean failBetweenSources = false;

    public boolean isDbDown() { return dbDown; }
    public void setDbDown(boolean dbDown) { this.dbDown = dbDown; }
    public boolean isFailBetweenSources() { return failBetweenSources; }
    public void setFailBetweenSources(boolean failBetweenSources) { this.failBetweenSources = failBetweenSources; }
}