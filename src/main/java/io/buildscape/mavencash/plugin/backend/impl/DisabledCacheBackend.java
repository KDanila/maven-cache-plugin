package io.buildscape.mavencash.plugin.backend.impl;

import io.buildscape.mavencash.plugin.backend.CacheBackend;

import java.io.File;

public class DisabledCacheBackend implements CacheBackend {

    private final boolean debugEnabled;

    public DisabledCacheBackend(boolean debugEnabled) {
        this.debugEnabled = debugEnabled;
    }

    @Override
    public boolean hasCache(String cacheKey) {
        if (debugEnabled) {
            System.out.println("[CACHE] Disabled backend: hasCache(" + cacheKey + ") -> false");
        }
        return false;
    }

    @Override
    public boolean downloadCache(String cacheKey, File targetDir) {
        if (debugEnabled) {
            System.out.println("[CACHE] Disabled backend: downloadCache(" + cacheKey + ") -> false");
        }
        return false;
    }

    @Override
    public boolean uploadCache(String cacheKey, File targetDir) {
        if (debugEnabled) {
            System.out.println("[CACHE] Disabled backend: uploadCache(" + cacheKey + ") -> false");
        }
        return false;
    }

    @Override
    public void close() {
        if (debugEnabled) {
            System.out.println("[CACHE] Disabled backend: close()");
        }
    }
}

