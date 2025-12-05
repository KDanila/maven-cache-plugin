# Maven Cache: Usage, Settings and Debugging

## Quick start
- Build extension: `mvn -DskipTests package`
- Add `.mvn/extensions.xml` to your project (see README)
- Configure `maven-cache.properties` with Redis details

## Configuration reference
- `cache.enabled` — enable/disable caching (default `true`)
- `cache.backend` — `redis` or `service`
- `cache.redis.host` / `cache.redis.port`
- `cache.redis.ttlSeconds` — default `604800` (7 days)
- `cache.redis.mock` — use JedisMock, no real Redis required
- `cache.service.url`, `cache.service.timeout.connect`, `cache.service.timeout.read`
- `cache.debug` — verbose logs
- Disable per run: `-Dmaven.cache.skip=true`

## Internals
- Key: `groupId:artifactId:hash`
- Hash inputs: sources (`src/main/java`), tests, resources, POM, `.mvn` configs, dependencies, plugins.
- Lifecycle hooks:
  - `afterProjectsRead` restores cache on hit
  - `afterSessionEnd` uploads cache for non-restored projects

## Redis debugging
- `scripts/redis-tools.sh ready` — check connectivity
- `scripts/redis-tools.sh keys 'io.buildscape:*'` — list cache keys
- `scripts/redis-tools.sh get 'key' | wc -c` — approximate payload size
- `scripts/redis-tools.sh del 'key'` — delete problematic keys
- `scripts/redis-tools.sh scenario-partial-loss '<artifactId>'` — remove keys for a specific module
- `scripts/redis-tools.sh flushdb` — full DB flush (confirm)

## Build scenarios
- Initial build (miss): normal build, then upload to cache
- Secondary build (hit): restore `target` and skip upload
- Partial build: only changed module is rebuilt, others restored
- Redis failure: build continues without cache

## Diagrams
- `docs/diagrams/maven_cache_sequence.puml`
- `docs/diagrams/maven_cache_components.puml`
- `docs/diagrams/maven_stages_variant.puml`

