# Gangland Warfare 0.24.0

Item tags without NBTAPI. Needs Keystone 2.0.0 or newer.

- NBTAPI is no longer a dependency: removed from `plugin.yml`, the Dependency check and every module pom.
- Gangland refuses to enable on Keystone 1.x, with one clear log line.
- Loot chest wand settings are written through `ItemBuilder.addTag`.
- gangland-api 4.0 (major bump): all ten module jars declare `Host_Api: 4.0`; a stale 3.x module jar is refused.

See [`migration-0.24.0.md`](../migration-0.24.0.md).
