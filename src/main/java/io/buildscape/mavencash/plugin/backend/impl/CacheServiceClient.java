package io.buildscape.mavencash.plugin.backend.impl;

import io.buildscape.mavencash.plugin.backend.CacheBackend;
import io.buildscape.mavencash.plugin.util.ZipUtils;
import org.apache.http.HttpEntity;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.mime.MultipartEntityBuilder;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;

import java.io.*;

public class CacheServiceClient implements CacheBackend {

    private final String baseUrl;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final boolean debugEnabled;

    public CacheServiceClient(String baseUrl, int connectTimeoutMs, int readTimeoutMs, boolean debugEnabled) {
        this.baseUrl = baseUrl;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
        this.debugEnabled = debugEnabled;
    }

    private CloseableHttpClient http() {
        RequestConfig cfg = RequestConfig.custom()
                .setConnectTimeout(connectTimeoutMs)
                .setSocketTimeout(readTimeoutMs)
                .build();
        return HttpClients.custom().setDefaultRequestConfig(cfg).build();
    }

    @Override
    public boolean hasCache(String cacheKey) {
        String url = baseUrl + "/cache/" + cacheKey + "/exists";
        HttpGet get = new HttpGet(url);
        try (CloseableHttpClient client = http(); CloseableHttpResponse resp = client.execute(get)) {
            if (resp.getStatusLine().getStatusCode() == 200) {
                try (InputStream is = resp.getEntity().getContent()) {
                    String s = new String(is.readAllBytes());
                    return "true".equalsIgnoreCase(s.trim());
                }
            }
        } catch (Exception e) {
            if (debugEnabled) {
                System.err.println("[CACHE] Service hasCache error: " + e.getMessage());
            }
        }
        return false;
    }

    @Override
    public boolean downloadCache(String cacheKey, File targetDir) {
        String url = baseUrl + "/cache/" + cacheKey;
        HttpGet get = new HttpGet(url);
        try (CloseableHttpClient client = http(); CloseableHttpResponse resp = client.execute(get)) {
            if (resp.getStatusLine().getStatusCode() == 200) {
                HttpEntity entity = resp.getEntity();
                try (InputStream is = entity.getContent()) {
                    if (!targetDir.exists()) targetDir.mkdirs();
                    return ZipUtils.unzipToDirectory(is, targetDir);
                }
            }
        } catch (Exception e) {
            if (debugEnabled) {
                System.err.println("[CACHE] Service download error: " + e.getMessage());
            }
        }
        return false;
    }

    @Override
    public boolean uploadCache(String cacheKey, File targetDir) {
        String url = baseUrl + "/cache/" + cacheKey;
        HttpPost post = new HttpPost(url);
        try {
            File tempZip = File.createTempFile("cache-upload-", ".zip");
            tempZip.deleteOnExit();
            if (!ZipUtils.zipDirectory(targetDir, tempZip)) {
                return false;
            }
            HttpEntity entity = MultipartEntityBuilder.create()
                    .addBinaryBody("file", tempZip)
                    .build();
            post.setEntity(entity);
            try (CloseableHttpClient client = http(); CloseableHttpResponse resp = client.execute(post)) {
                int code = resp.getStatusLine().getStatusCode();
                return code >= 200 && code < 300;
            }
        } catch (Exception e) {
            if (debugEnabled) {
                System.err.println("[CACHE] Service upload error: " + e.getMessage());
            }
        }
        return false;
    }

    @Override
    public void close() { }
}

