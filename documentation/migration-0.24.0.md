# Migration to 0.24.0 "Item tags without NBTAPI"
[← Back to Documentation Index](./README.md)

Upgrade from 0.23.2. Gangland Warfare no longer needs the NBTAPI plugin. Custom item tags now live in the item's own
persistent data container, written by Keystone 2.0.0. The full design, the storage format and the server upgrade
steps are in Keystone's `docs/phase-h23-item-tags.md`; read its upgrade guide before you touch a live server.

## 1. Dependencies
- **Keystone 2.0.0 or newer is required.** Gangland refuses to enable on Keystone 1.x and logs one line saying so.
  Update Keystone first, then Gangland. Keystone 2.0.0 logs an error for every plugin that still depends on both
  Keystone and NBTAPI, which marks a build made for Keystone 1.x.
- **NBTAPI is no longer required.** `plugin.yml` no longer lists it and the Dependency check no longer looks for it.
  You may remove the NBTAPI jar once every other plugin on the server is done with it.
- **gangland-api 4.0** (a major bump, see section 3).
- Bartizan: use the release made for Keystone 2 (0.7.0).

## 2. What changes for items
- Items players already own keep working: Keystone 2 still reads the old NBTAPI root tags and converts a stack the
  first time Gangland touches it.
- New and re-tagged items store their tags in the PDC. Outside tools that match root NBT (DeluxeMenus filters,
  `/clear` predicates, datapacks) do not see newly created items.
- Loot chest wands are now tagged through `ItemBuilder.addTag`, like every other Gangland item.
- Unique items and seized inventories are not covered by this page yet; see the Keystone guide for rollback notes.

## 3. Module API 4.0
`GanglandApi.VERSION` is `"4.0"`. No type changed, but a module jar built for 3.x still expects NBTAPI. Every shipped
`module.yml` now declares `Host_Api: 4.0`, and the existing Host_Api rule refuses a stale 3.x jar with
`module.host.incompatible`. Replace every jar in `plugins/Gangland_Warfare/modules/` with its 0.24.0 build; do not mix.
