# Maven Cache Extension

A Maven lifecycle extension that caches module build outputs (`target/`) in Redis using a content-aware key `groupId:artifactId:hash`. It restores on cache hit and uploads on session end for cache miss cases.

## Installation
- Build: `mvn -DskipTests package`
- Publish the JAR to your artifact repository (optional) or use GitHub Releases.

## GitHub Publication
- Create a new repository and push the contents of `standalone/maven-cache-extension` as the root.
- Tag a version: `git tag v1.0.0 && git push --tags`.
- Create a GitHub Release for the tag and attach `target/maven-cache-extension-1.0.0.jar`.
- Consumers can download the JAR and place it under project `.mvn/extensions/` or reference via a private repository manager.

## Quick Start
- Build the extension:
  - `mvn -DskipTests package`
- Enable in your project:
  - Create `.mvn/extensions.xml` with the extension coordinates (see above)
  - Add `maven-cache.properties` next to `pom.xml` with Redis settings
- First run (no cache yet):
  - `mvn -DskipTests clean install` — build proceeds normally, cache will be uploaded
- Second run (cache hit):
  - `mvn -DskipTests clean install` — cache is restored, build is faster
- Local demo without Redis (mock):
  - Set `cache.redis.mock=true` in `maven-cache.properties`
  - Optional: `cache.redis.mock.store=mock-cache` to persist mock files
- Example project:
  - See `examples/minimal` for a tiny multi-module project wired to this extension

## Enable in your project
Create `.mvn/extensions.xml` in the root of the project:
```xml
<?xml version="1.0" encoding="UTF-8"?>
<extensions>
  <extension>
    <groupId>io.buildscape</groupId>
    <artifactId>maven-cache-extension</artifactId>
    <version>1.0.0</version>
  </extension>
</extensions>
```

Add `maven-cache.properties` next to `pom.xml`:
```
cache.backend=redis
cache.redis.host=localhost
cache.redis.port=6379
cache.redis.ttlSeconds=604800
cache.debug=true
```

You can also place `~/.m2/maven-cache.properties` for user-level defaults.

### Minimal Example
- Create a simple multi-module project and enable the extension via `.mvn/extensions.xml`.
- Run `mvn -DskipTests clean install` twice; second run prints `[CACHE] Cache hit` and restores `target`.

## Configuration
- `cache.enabled=true|false` — master switch
- `cache.backend=redis|service` — current focus: `redis`
- `cache.redis.host` / `cache.redis.port` — Redis location
- `cache.redis.ttlSeconds` — TTL of cache entries (seconds)
- `cache.redis.mock=true|false` — enable JedisMock for local runs
- `cache.service.url` — HTTP cache service base URL (if `service` backend)
- `cache.service.timeout.connect` / `cache.service.timeout.read` — timeouts
- `cache.debug=true|false` — verbose logs with `[CACHE]`
- Disable per run: `mvn -Dmaven.cache.skip=true clean install`

## How it works
- On `afterProjectsRead`, the extension calculates a hash per project based on sources, resources, POM, dependencies and plugins; forms `groupId:artifactId:<hash>`.
- If `hasCache(key)` → restore `target/` from Redis; mark project as restored.
- On `afterSessionEnd`, for non-restored projects → zip `target/` and upload to Redis with TTL.
- JedisPool is used to manage connections.

## Redis tools
See `scripts/redis-tools.sh`:
- `ready` — ping Redis
- `keys [pattern]` — list keys
- `get <key>` — print raw value
- `del <key>` — delete key
- `scenario-partial-loss <artifactId>` — remove keys for artifact
- `flushdb` — flush database (confirm)

## Diagrams (PlantUML)
- Sequence: `docs/diagrams/maven_cache_sequence.puml`
- Components: `docs/diagrams/maven_cache_components.puml`
- Maven stages variants: `docs/diagrams/maven_stages_variant.puml`

## Integration tests
- `IntegrationCacheIT` (disabled by default) generates a small multi-module project and tests: initial build (miss), secondary build (hit), partial rebuild (one module changed), Redis failure (network/unavailable).
- Run manually in a suitable environment: remove `@Disabled`, use `-Dcache.redis.mock=true` or configure a real Redis; command: `mvn -Dtest=IntegrationCacheIT test`.

## Security
- No secrets are logged.
- Redis credentials (if needed) should be configured via secure means; this extension uses host/port only.

## Troubleshooting
- Enable debug: `cache.debug=true` to see `[CACHE]` output.
- Verify Redis with `redis-tools.sh ready`; inspect keys with `keys 'io.buildscape:*'`.
- If Redis is down or partial data is missing, builds continue without cache.

## CI/CD
- CI workflow runs tests on pushes and PRs.
- Release workflow builds on tag `v*` and publishes the JAR to GitHub Releases.
- See `.github/workflows/ci.yml` and `.github/workflows/release.yml`.
