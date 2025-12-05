package io.buildscape.mavencash.plugin.backend;

import java.io.File;

public interface CacheBackend {
    boolean hasCache(String cacheKey);
    boolean downloadCache(String cacheKey, File targetDir);
    boolean uploadCache(String cacheKey, File targetDir);
    void close();
}

