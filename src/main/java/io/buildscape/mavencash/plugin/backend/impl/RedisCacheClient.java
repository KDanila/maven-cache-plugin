package io.buildscape.mavencash.plugin.backend.impl;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

import io.buildscape.mavencash.plugin.backend.CacheBackend;
import io.buildscape.mavencash.plugin.util.ZipUtils;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;
import redis.clients.jedis.params.SetParams;

public class RedisCacheClient implements CacheBackend {

    private final String redisHost;
    private final int redisPort;
    private final boolean debugEnabled;
    private final boolean mockEnabled;
    private final int ttlSeconds;
    private JedisPool pool;
    private Path mockStoreDir;

    public RedisCacheClient() {
        Properties config = loadConfiguration();
        this.redisHost = config.getProperty("cache.redis.host", "localhost");
        this.redisPort = Integer.parseInt(config.getProperty("cache.redis.port", "6379"));
        this.debugEnabled = Boolean.parseBoolean(config.getProperty("cache.debug", "false"));
        this.mockEnabled = resolveMockEnabled(config);
        this.ttlSeconds = Integer.parseInt(config.getProperty("cache.redis.ttlSeconds", "604800"));
        if (!mockEnabled) {
            this.pool = createPool(redisHost, redisPort);
        } else {
            this.mockStoreDir = resolveMockStoreDir(config);
            try { Files.createDirectories(this.mockStoreDir); } catch (IOException ignored) {}
        }
    }

    public RedisCacheClient(String redisHost, int redisPort, boolean debugEnabled) {
        this.redisHost = redisHost;
        this.redisPort = redisPort;
        this.debugEnabled = debugEnabled;
        this.mockEnabled = false;
        this.ttlSeconds = 604800;
        this.pool = createPool(redisHost, redisPort);
        if (debugEnabled) {
            System.out.println("[CACHE] Initialized RedisCacheClient (Jedis) at " + redisHost + ":" + redisPort);
        }
    }

    private Properties loadConfiguration() {
        Properties props = new Properties();
        Path userConfig = Paths.get(System.getProperty("user.home"), ".m2", "maven-cache.properties");
        if (Files.exists(userConfig)) {
            try (InputStream is = Files.newInputStream(userConfig)) {
                props.load(is);
                if (debugEnabled) {
                    System.out.println("[CACHE] Loaded configuration from: " + userConfig);
                }
            } catch (IOException e) {
                System.err.println("[CACHE] Failed to load user config: " + e.getMessage());
            }
        }
        Path projectConfig = Paths.get("maven-cache.properties");
        if (Files.exists(projectConfig)) {
            try (InputStream is = Files.newInputStream(projectConfig)) {
                props.load(is);
                if (debugEnabled) {
                    System.out.println("[CACHE] Loaded configuration from: " + projectConfig);
                }
            } catch (IOException e) {
                System.err.println("[CACHE] Failed to load project config: " + e.getMessage());
            }
        }
        return props;
    }

    private boolean resolveMockEnabled(Properties props) {
        String sys = System.getProperty("cache.redis.mock");
        if (sys != null) {
            return Boolean.parseBoolean(sys);
        }
        String env = System.getenv("CACHE_REDIS_MOCK");
        if (env != null) {
            return Boolean.parseBoolean(env);
        }
        String cfg = props.getProperty("cache.redis.mock");
        if (cfg != null) {
            return Boolean.parseBoolean(cfg);
        }
        return false;
    }

    private Path resolveMockStoreDir(Properties props) {
        String p = System.getProperty("cache.redis.mock.store");
        if (p == null) {
            p = props.getProperty("cache.redis.mock.store");
        }
        if (p != null && !p.isBlank()) {
            return Paths.get(p);
        }
        return Paths.get(System.getProperty("user.home"), ".m2", "maven-cache-mock");
    }

    private JedisPool createPool(String host, int port) {
        JedisPoolConfig cfg = new JedisPoolConfig();
        cfg.setMaxTotal(16);
        cfg.setMaxIdle(8);
        cfg.setMinIdle(1);
        cfg.setTestOnBorrow(true);
        cfg.setTestWhileIdle(true);
        return new JedisPool(cfg, host, port);
    }

    private Jedis getJedis() {
        if (mockEnabled) {
            return null;
        }
        return pool.getResource();
    }

    @Override
    public boolean hasCache(String cacheKey) {
        if (mockEnabled) {
            try {
                Path f = mockStoreDir.resolve(sanitize(cacheKey));
                if (!Files.exists(f)) return false;
                if (ttlSeconds > 0) {
                    long ageSec = (System.currentTimeMillis() - Files.getLastModifiedTime(f).toMillis()) / 1000L;
                    if (ageSec > ttlSeconds) {
                        try { Files.deleteIfExists(f); } catch (IOException ignored) {}
                        return false;
                    }
                }
                return true;
            } catch (Exception e) {
                if (debugEnabled) System.err.println("[CACHE] Mock hasCache error: " + e.getMessage());
                return false;
            }
        }
        try (Jedis jedis = getJedis()) {
            try { jedis.ping(); } catch (Exception e) { return false; }
            return jedis.exists(cacheKey);
        } catch (Exception e) {
            if (debugEnabled) {
                System.err.println("[CACHE] Error checking cache existence: " + e.getMessage());
            }
            return false;
        }
    }

    @Override
    public boolean downloadCache(String cacheKey, File targetDir) {
        if (mockEnabled) {
            try {
                Path f = mockStoreDir.resolve(sanitize(cacheKey));
                byte[] zipData = Files.readAllBytes(f);
                if (zipData == null) return false;
                if (!targetDir.exists()) targetDir.mkdirs();
                try (InputStream in = new ByteArrayInputStream(zipData)) {
                    return ZipUtils.unzipToDirectory(in, targetDir);
                }
            } catch (Exception e) {
                if (debugEnabled) System.err.println("[CACHE] Mock download error: " + e.getMessage());
                return false;
            }
        }
        try (Jedis jedis = getJedis()) {
            try { jedis.ping(); } catch (Exception e) { return false; }

            byte[] key = cacheKey.getBytes(StandardCharsets.UTF_8);
            byte[] zipData = jedis.get(key);
            if (zipData == null) {
                return false;
            }
            if (!targetDir.exists()) {
                targetDir.mkdirs();
            }
            try (InputStream in = new ByteArrayInputStream(zipData)) {
                return ZipUtils.unzipToDirectory(in, targetDir);
            }
        } catch (Exception e) {
            if (debugEnabled) {
                System.err.println("[CACHE] Error downloading cache: " + e.getMessage());
            }
            return false;
        }
    }

    @Override
    public boolean uploadCache(String cacheKey, File targetDir) {
        if (mockEnabled) {
            try {
                File tempZip = File.createTempFile("maven-cache-", ".zip");
                tempZip.deleteOnExit();
                if (!ZipUtils.zipDirectory(targetDir, tempZip)) {
                    return false;
                }
                byte[] zipData = Files.readAllBytes(tempZip.toPath());
                tempZip.delete();
                Path f = mockStoreDir.resolve(sanitize(cacheKey));
                Files.write(f, zipData);
                return true;
            } catch (Exception e) {
                if (debugEnabled) System.err.println("[CACHE] Mock upload error: " + e.getMessage());
                return false;
            }
        }
        try (Jedis jedis = getJedis()) {
            try { jedis.ping(); } catch (Exception e) { return false; }
            File tempZip = File.createTempFile("maven-cache-", ".zip");
            tempZip.deleteOnExit();
            if (!ZipUtils.zipDirectory(targetDir, tempZip)) {
                return false;
            }
            byte[] zipData = Files.readAllBytes(tempZip.toPath());
            tempZip.delete();
            byte[] key = cacheKey.getBytes(StandardCharsets.UTF_8);
            SetParams params = new SetParams();
            if (ttlSeconds > 0) {
                params.ex(ttlSeconds);
            }
            String status = jedis.set(key, zipData, params);
            return "OK".equalsIgnoreCase(status);
        } catch (Exception e) {
            if (debugEnabled) {
                System.err.println("[CACHE] Error uploading cache: " + e.getMessage());
            }
            return false;
        }
    }

    @Override
    public void close() {
        if (!mockEnabled && pool != null) {
            try { pool.close(); } catch (Exception ignored) {}
        }
    }

    private String sanitize(String key) {
        return key.replaceAll("[^a-zA-Z0-9:_-]", "_");
    }
}
