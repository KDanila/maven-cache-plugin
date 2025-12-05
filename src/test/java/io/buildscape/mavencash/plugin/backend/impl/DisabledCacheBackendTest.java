package io.buildscape.mavencash.plugin.backend.impl;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import java.io.File;

public class DisabledCacheBackendTest {

    @Test
    public void testDisabledBackendAlwaysReturnsFalse() {
        DisabledCacheBackend backend = new DisabledCacheBackend(false);
        assertFalse(backend.hasCache("test-key"));
        assertFalse(backend.downloadCache("test-key", new File("target")));
        assertFalse(backend.uploadCache("test-key", new File("target")));
        assertDoesNotThrow(backend::close);
    }

    @Test
    public void testDisabledBackendWithDebug() {
        DisabledCacheBackend backend = new DisabledCacheBackend(true);
        assertFalse(backend.hasCache("test-key"));
        assertFalse(backend.downloadCache("test-key", new File("target")));
        assertFalse(backend.uploadCache("test-key", new File("target")));
        assertDoesNotThrow(backend::close);
    }
}

