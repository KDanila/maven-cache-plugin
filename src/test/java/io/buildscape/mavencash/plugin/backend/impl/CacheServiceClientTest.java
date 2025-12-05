package io.buildscape.mavencash.plugin.backend.impl;

import io.buildscape.mavencash.plugin.backend.CacheBackend;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class CacheServiceClientTest {

    private HttpServer server;
    private String baseUrl;
    private volatile boolean existsFlag;
    private volatile byte[] zipPayload;
    private volatile boolean downloadOk;
    private volatile boolean uploadOk;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/cache", new CacheHandler());
        server.setExecutor(Executors.newFixedThreadPool(2));
        server.start();
        baseUrl = "http://localhost:" + server.getAddress().getPort();

        existsFlag = true;
        zipPayload = createZipPayload();
        downloadOk = true;
        uploadOk = true;
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void hasCache_true_whenServiceResponds200True() {
        CacheBackend client = new CacheServiceClient(baseUrl, 2000, 5000, true);
        assertTrue(client.hasCache("abc"));
        client.close();
    }

    @Test
    void downloadCache_success_whenZipReturned() throws Exception {
        CacheBackend client = new CacheServiceClient(baseUrl, 2000, 5000, true);
        File target = Files.createTempDirectory("service-download").toFile();
        assertTrue(client.downloadCache("abc", target));
        assertTrue(new File(target, "file.txt").exists());
        client.close();
    }

    @Test
    void uploadCache_success_on200() throws Exception {
        CacheBackend client = new CacheServiceClient(baseUrl, 2000, 5000, true);
        File target = Files.createTempDirectory("service-upload").toFile();
        Files.writeString(new File(target, "file.txt").toPath(), "payload");
        assertTrue(client.uploadCache("abc", target));
        client.close();
    }

    @Test
    void hasCache_false_whenServiceResponds200False() {
        existsFlag = false;
        CacheBackend client = new CacheServiceClient(baseUrl, 2000, 5000, true);
        assertFalse(client.hasCache("abc"));
        client.close();
    }

    @Test
    void downloadCache_fails_on404() throws Exception {
        downloadOk = false;
        CacheBackend client = new CacheServiceClient(baseUrl, 2000, 5000, true);
        File target = Files.createTempDirectory("service-download-fail").toFile();
        assertFalse(client.downloadCache("abc", target));
        client.close();
    }

    @Test
    void uploadCache_fails_on500() throws Exception {
        uploadOk = false;
        CacheBackend client = new CacheServiceClient(baseUrl, 2000, 5000, true);
        File target = Files.createTempDirectory("service-upload-fail").toFile();
        Files.writeString(new File(target, "file.txt").toPath(), "payload");
        assertFalse(client.uploadCache("abc", target));
        client.close();
    }

    private class CacheHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange ex) throws IOException {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            String[] parts = path.split("/");
            if (parts.length >= 4 && "exists".equals(parts[3]) && "GET".equals(method)) {
                byte[] resp = (existsFlag ? "true" : "false").getBytes();
                ex.sendResponseHeaders(200, resp.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(resp); }
                return;
            }
            if (parts.length >= 3 && "GET".equals(method)) {
                if (!downloadOk) {
                    ex.sendResponseHeaders(404, -1);
                    ex.close();
                    return;
                }
                ex.sendResponseHeaders(200, zipPayload.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(zipPayload); }
                return;
            }
            if (parts.length >= 3 && "POST".equals(method)) {
                try (InputStream is = ex.getRequestBody()) { while (is.read(new byte[1024]) > 0) {} }
                ex.sendResponseHeaders(uploadOk ? 200 : 500, -1);
                ex.close();
                return;
            }
            ex.sendResponseHeaders(404, -1);
            ex.close();
        }
    }

    private byte[] createZipPayload() throws Exception {
        File dir = Files.createTempDirectory("zip-src").toFile();
        Files.writeString(new File(dir, "file.txt").toPath(), "data");
        File zip = File.createTempFile("payload", ".zip");
        io.buildscape.mavencash.plugin.util.ZipUtils.zipDirectory(dir, zip);
        byte[] bytes = Files.readAllBytes(zip.toPath());
        zip.delete();
        return bytes;
    }
}

