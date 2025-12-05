package io.buildscape.mavencash.plugin.util;

import org.apache.maven.project.MavenProject;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Collectors;

public class ProjectHashUtils {

    public static String calculateHash(MavenProject project) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            // Core project identifiers
            update(md, project.getGroupId());
            update(md, project.getArtifactId());
            update(md, project.getVersion());

            // POM content
            File pom = project.getFile();
            if (pom != null && pom.exists()) {
                update(md, Files.readAllBytes(pom.toPath()));
            }

            // Sources and tests
            File basedir = project.getBasedir();
            updateDirectory(md, new File(basedir, "src/main/java"));
            updateDirectory(md, new File(basedir, "src/test/java"));
            updateDirectory(md, new File(basedir, "src/main/resources"));

            // Important configs
            updateIfExists(md, new File(basedir, ".mvn/maven.config"));
            updateIfExists(md, new File(basedir, ".mvn/wrapper/maven-wrapper.properties"));

            // Dependencies (artifactIds and versions)
            String deps = project.getArtifacts().stream()
                    .map(a -> a.getGroupId() + ":" + a.getArtifactId() + ":" + a.getVersion())
                    .sorted()
                    .collect(Collectors.joining(";"));
            update(md, deps);

            // Plugins identifiers
            if (project.getBuild() != null && project.getBuild().getPlugins() != null) {
                String plugins = project.getBuild().getPlugins().stream()
                        .map(p -> p.getGroupId() + ":" + p.getArtifactId() + ":" + (p.getVersion() == null ? "" : p.getVersion()))
                        .sorted()
                        .collect(Collectors.joining(";"));
                update(md, plugins);
            }

            byte[] digest = md.digest();
            return toHex(digest);
        } catch (Exception e) {
            return UUID.randomUUID().toString();
        }
    }

    private static void update(MessageDigest md, String s) {
        if (s != null) {
            md.update(s.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void update(MessageDigest md, byte[] bytes) {
        if (bytes != null) {
            md.update(bytes);
        }
    }

    private static void updateDirectory(MessageDigest md, File dir) throws IOException {
        if (dir == null || !dir.exists()) return;
        List<Path> files;
        try (var stream = Files.walk(dir.toPath())) {
            files = stream.filter(Files::isRegularFile).sorted().collect(Collectors.toList());
        }
        for (Path p : files) {
            md.update(p.toString().getBytes(StandardCharsets.UTF_8));
            md.update(Files.readAllBytes(p));
        }
    }

    private static void updateIfExists(MessageDigest md, File file) throws IOException {
        if (file != null && file.exists()) {
            md.update(Files.readAllBytes(file.toPath()));
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}

