package io.buildscape.mavencash.plugin.backend;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;

import io.buildscape.mavencash.plugin.backend.impl.CacheServiceClient;
import io.buildscape.mavencash.plugin.backend.impl.DisabledCacheBackend;
import io.buildscape.mavencash.plugin.backend.impl.RedisCacheClient;

public class CacheBackendFactory {

    private static final String CONFIG_FILE = "maven-cache.properties";

    public static CacheBackend createCacheBackend() {
        Properties config = loadConfiguration();
        boolean enabled = Boolean.parseBoolean(config.getProperty("cache.enabled", "true"));
        boolean debugEnabled = Boolean.parseBoolean(config.getProperty("debug.enabled", "false"));
        if (!enabled) {
            return new DisabledCacheBackend(debugEnabled);
        }
        String backend = config.getProperty("cache.backend", "redis");
        switch (backend.toLowerCase()) {
            case "redis":
                return createRedisBackend(config, debugEnabled);
            case "service":
                return createServiceBackend(config, debugEnabled);
            default:
                System.err.println("[CACHE] Unknown backend type: " + backend + ". Using disabled mode.");
                return new DisabledCacheBackend(debugEnabled);
        }
    }

    private static CacheBackend createRedisBackend(Properties config, boolean debugEnabled) {
        return new RedisCacheClient();
    }

    private static CacheBackend createServiceBackend(Properties config, boolean debugEnabled) {
        String serviceUrl = config.getProperty("cache.service.url", "http://localhost:8080");
        int connectTimeout = Integer.parseInt(config.getProperty("cache.service.timeout.connect", "5000"));
        int readTimeout = Integer.parseInt(config.getProperty("cache.service.timeout.read", "30000"));
        return new CacheServiceClient(serviceUrl, connectTimeout, readTimeout, debugEnabled);
    }

    private static Properties loadConfiguration() {
        Properties config = new Properties();
        File userConfig = new File(System.getProperty("user.home"), ".m2/" + CONFIG_FILE);
        if (userConfig.exists()) {
            try (FileInputStream fis = new FileInputStream(userConfig)) {
                config.load(fis);
                System.out.println("[CACHE] Loaded configuration from: " + userConfig.getAbsolutePath());
                return config;
            } catch (IOException e) {
                System.err.println("[CACHE] Error loading user config: " + e.getMessage());
            }
        }
        File projectConfig = new File(CONFIG_FILE);
        if (projectConfig.exists()) {
            try (FileInputStream fis = new FileInputStream(projectConfig)) {
                config.load(fis);
                System.out.println("[CACHE] Loaded configuration from: " + projectConfig.getAbsolutePath());
                return config;
            } catch (IOException e) {
                System.err.println("[CACHE] Error loading project config: " + e.getMessage());
            }
        }
        System.out.println("[CACHE] No configuration file found, using defaults");
        return config;
    }
}
