package io.buildscape.mavencash.plugin;

import org.apache.maven.AbstractMavenLifecycleParticipant;
import org.apache.maven.MavenExecutionException;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.project.MavenProject;
import org.codehaus.plexus.component.annotations.Component;
import org.codehaus.plexus.component.annotations.Requirement;
import org.codehaus.plexus.logging.Logger;

import io.buildscape.mavencash.plugin.backend.CacheBackendFactory;
import io.buildscape.mavencash.plugin.util.ProjectHashUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;

@Component(role = AbstractMavenLifecycleParticipant.class, hint = "cache-extension")
public class MavenCacheExtension extends AbstractMavenLifecycleParticipant {

    @Requirement
    private Logger logger;

    private io.buildscape.mavencash.plugin.backend.CacheBackend cacheBackend;

    @Override
    public void afterProjectsRead(MavenSession session) throws MavenExecutionException {
        if (!shouldActivateCaching(session)) {
            return;
        }
        if (this.cacheBackend == null) {
            this.cacheBackend = CacheBackendFactory.createCacheBackend();
        }
        logger.info("Maven Cache Extension activated for session with " + session.getProjects().size() + " projects");
        System.out.println("[CACHE] Maven Cache Extension activated for session with " + session.getProjects().size() + " projects");
        for (MavenProject project : session.getProjects()) {
            try {
                processProject(project, session);
            } catch (Exception e) {
                logger.warn("Failed to process cache for project: " + project.getArtifactId(), e);
            }
        }
    }

    private void processProject(MavenProject project, MavenSession session) throws IOException {
        String projectHash = ProjectHashUtils.calculateHash(project);
        String cacheKey = generateCacheKey(project, projectHash);
        System.out.println("[CACHE] Processing project: " + project.getArtifactId());
        System.out.println("[CACHE] Project hash: " + projectHash);
        System.out.println("[CACHE] Cache key: " + cacheKey);
        logger.info("Checking cache for project: " + project.getArtifactId() + " with hash: " + projectHash);
        File targetDir = new File(project.getBuild().getDirectory());
        if (cacheBackend.hasCache(cacheKey)) {
            System.out.println("[CACHE] Cache hit for " + project.getArtifactId());
            logger.info("Cache hit for project: " + project.getArtifactId());
            if (targetDir.exists()) {
                deleteDirectory(targetDir.toPath());
            }
            if (cacheBackend.downloadCache(cacheKey, targetDir)) {
                System.out.println("[CACHE] Successfully restored " + project.getArtifactId() + " from cache");
                logger.info("Successfully restored from cache: " + project.getArtifactId());
                markProjectAsRestoredFromCache(project);
            } else {
                System.out.println("[CACHE] Failed to restore " + project.getArtifactId() + " from cache");
                logger.warn("Failed to download cache for project: " + project.getArtifactId());
            }
        } else {
            System.out.println("[CACHE] Cache miss for " + project.getArtifactId());
            logger.info("Cache miss for project: " + project.getArtifactId());
            registerForCaching(project, cacheKey);
        }
    }

    @Override
    public void afterSessionEnd(MavenSession session) throws MavenExecutionException {
        if (cacheBackend == null) {
            return;
        }
        if (cacheBackend instanceof io.buildscape.mavencash.plugin.backend.impl.DisabledCacheBackend) {
            cacheBackend.close();
            return;
        }
        logger.info("Session ended, uploading cache for built projects");
        System.out.println("[CACHE] Session ended, uploading cache for built projects");
        for (MavenProject project : session.getProjects()) {
            String cacheKey = (String) project.getContextValue("cache.key");
            if (cacheKey != null && !isProjectRestoredFromCache(project)) {
                try {
                    File targetDir = new File(project.getBuild().getDirectory());
                    if (!targetDir.exists() || targetDir.listFiles() == null || targetDir.listFiles().length == 0) {
                        System.out.println("[CACHE] Skipping " + project.getArtifactId() + " - no target directory");
                        logger.warn("Skipping cache upload for " + project.getArtifactId() + " - no target directory");
                        continue;
                    }
                    System.out.println("[CACHE] Uploading cache for " + project.getArtifactId());
                    uploadProjectToCache(project, cacheKey);
                } catch (Exception e) {
                    System.err.println("[CACHE] Error uploading cache for " + project.getArtifactId() + ": " + e.getMessage());
                    logger.warn("Failed to upload cache for project: " + project.getArtifactId(), e);
                }
            }
        }
        cacheBackend.close();
    }

    private boolean shouldActivateCaching(MavenSession session) {
        String skipCache = System.getProperty("maven.cache.skip");
        if ("true".equalsIgnoreCase(skipCache)) {
            logger.info("Cache disabled by maven.cache.skip system property");
            System.out.println("[CACHE] Cache disabled by maven.cache.skip system property");
            return false;
        }
        if (session.getUserProperties().getProperty("maven.cache.skip") != null) {
            String userSkipCache = session.getUserProperties().getProperty("maven.cache.skip");
            if ("true".equalsIgnoreCase(userSkipCache)) {
                logger.info("Cache disabled by maven.cache.skip user property");
                System.out.println("[CACHE] Cache disabled by maven.cache.skip user property");
                return false;
            }
        }
        List<String> goals = session.getGoals();
        if (goals == null || goals.isEmpty()) {
            return false;
        }
        for (String goal : goals) {
            if (goal.equals("compile") ||
                goal.equals("test-compile") ||
                goal.equals("test") ||
                goal.equals("package") ||
                goal.equals("install") ||
                goal.equals("deploy") ||
                goal.equals("verify")) {
                return true;
            }
            if (goal.contains("compile") ||
                goal.contains("test") ||
                goal.contains("package") ||
                goal.contains("install") ||
                goal.contains("deploy")) {
                return true;
            }
        }
        return false;
    }

    private String generateCacheKey(MavenProject project, String hash) {
        return String.format("%s:%s:%s",
            project.getGroupId(),
            project.getArtifactId(),
            hash);
    }

    private void markProjectAsRestoredFromCache(MavenProject project) {
        project.setContextValue("cache.restored", true);
    }

    private boolean isProjectRestoredFromCache(MavenProject project) {
        return Boolean.TRUE.equals(project.getContextValue("cache.restored"));
    }

    private void registerForCaching(MavenProject project, String cacheKey) {
        project.setContextValue("cache.key", cacheKey);
    }

    private void uploadProjectToCache(MavenProject project, String cacheKey) throws IOException {
        File targetDir = new File(project.getBuild().getDirectory());
        if (targetDir.exists() && targetDir.isDirectory()) {
            logger.info("Uploading to cache: " + project.getArtifactId());
            if (cacheBackend.uploadCache(cacheKey, targetDir)) {
                logger.info("Successfully uploaded to cache: " + project.getArtifactId());
            } else {
                logger.warn("Failed to upload to cache: " + project.getArtifactId());
            }
        }
    }

    private void deleteDirectory(Path directory) throws IOException {
        if (Files.exists(directory)) {
            Files.walk(directory)
                .sorted((a, b) -> b.compareTo(a))
                .forEach(path -> {
                    try {
                        Files.delete(path);
                    } catch (IOException e) {
                        logger.warn("Failed to delete: " + path, e);
                    }
                });
        }
    }
}

