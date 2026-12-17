# Gangland Warfare 0.24.0

Item tags without NBTAPI. Needs Keystone 2.0.0 or newer.

**Upgrading: back up first, then replace Keystone, Bartizan, Gangland Warfare and every module jar in the same restart.**
Never start Keystone 2.0.0 with an older Gangland or Bartizan; they can damage items. Steps:
[migration-0.24.0.md](../migration-0.24.0.md).

- NBTAPI is no longer a dependency: removed from `plugin.yml`, the Dependency check and every module pom.
- Gangland refuses to enable on Keystone 1.x, with one clear log line.
- Loot chest wand settings are written through `ItemBuilder.addTag`.
- Unique items are recognised by identity (registered `uniqueItem` and material), so old and new copies count as one.
  `UniqueItem.TAG_NAMES` names every tag the builder writes; recognised stacks are converted on join (inventory and
  ender chest, main thread, before the grant) and on a seized-inventory restore.
- Seized-inventory restore: a unique item gained in jail is dropped when the seized inventory holds the same unique
  item, even when the two are not `isSimilar` (an old and a new copy). An `Allow_Duplicates` item (fuel can, lockpick,
  loot key) and a stack with an unregistered `uniqueItem` are always kept.
- gangland-api 4.0 (major bump): all ten module jars declare `Host_Api: 4.0`; a stale 3.x module jar is refused.

See [`migration-0.24.0.md`](../migration-0.24.0.md).
