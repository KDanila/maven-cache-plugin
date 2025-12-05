package io.buildscape.mavencash.plugin.backend;

import io.buildscape.mavencash.plugin.backend.impl.CacheServiceClient;
import io.buildscape.mavencash.plugin.backend.impl.DisabledCacheBackend;
import io.buildscape.mavencash.plugin.backend.impl.RedisCacheClient;
import io.buildscape.mavencash.plugin.backend.CacheBackendFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class CacheBackendFactoryTest {

    @TempDir
    Path tempHome;

    private String originalUserHome;

    private void writeUserM2Config(Properties props) throws IOException {
        originalUserHome = System.getProperty("user.home");
        System.setProperty("user.home", tempHome.toString());
        Path m2 = tempHome.resolve(".m2");
        Files.createDirectories(m2);
        File config = m2.resolve("maven-cache.properties").toFile();
        try (FileOutputStream fos = new FileOutputStream(config)) {
            props.store(fos, "test config");
        }
    }

    @AfterEach
    void cleanup() throws IOException {
        if (originalUserHome != null) {
            System.setProperty("user.home", originalUserHome);
        }
        File projectConfig = new File("maven-cache.properties");
        if (projectConfig.exists()) {
            projectConfig.delete();
        }
    }

    @Test
    void returnsDisabledBackendWhenDisabledFlagFalse() throws IOException {
        Properties props = new Properties();
        props.setProperty("cache.enabled", "false");
        writeUserM2Config(props);
        CacheBackend backend = CacheBackendFactory.createCacheBackend();
        assertTrue(backend instanceof DisabledCacheBackend);
    }

    @Test
    void returnsRedisBackendWhenConfigured() throws IOException {
        Properties props = new Properties();
        props.setProperty("cache.enabled", "true");
        props.setProperty("cache.backend", "redis");
        props.setProperty("cache.redis.host", "127.0.0.1");
        props.setProperty("cache.redis.port", "6379");
        writeUserM2Config(props);
        CacheBackend backend = CacheBackendFactory.createCacheBackend();
        assertTrue(backend instanceof RedisCacheClient);
    }

    @Test
    void returnsServiceBackendWhenConfigured() throws IOException {
        Properties props = new Properties();
        props.setProperty("cache.enabled", "true");
        props.setProperty("cache.backend", "service");
        props.setProperty("cache.service.url", "http://localhost:8080");
        props.setProperty("cache.service.timeout.connect", "1000");
        props.setProperty("cache.service.timeout.read", "2000");
        writeUserM2Config(props);
        CacheBackend backend = CacheBackendFactory.createCacheBackend();
        assertTrue(backend instanceof CacheServiceClient);
    }
}

