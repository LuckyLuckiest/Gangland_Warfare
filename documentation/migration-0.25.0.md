# Migration to 0.25.0 "Item tags without NBTAPI"
[← Back to Documentation Index](./README.md)

Upgrade from 0.24.1. Gangland Warfare no longer needs the NBTAPI plugin. Custom item tags now live in the item's own
persistent data container, written by Keystone 2.0.0. The full design, the storage format and the server upgrade
steps are in Keystone's `docs/phase-h23-item-tags.md`; read its upgrade guide before you touch a live server.

## 1. Dependencies
- **Keystone 2.0.0 or newer is required.** Gangland refuses to enable on Keystone 1.x and logs one line saying so.
  Replace Keystone, Bartizan, Gangland and every module jar in the same restart; never boot Keystone 2.0.0 with the
  old Gangland or Bartizan. Those old jars have no version gate, so they run, and they can duplicate unique items,
  hide loot wand edits and stop old ammo from loading. Keystone 2.0.0 logs an error for every plugin that still
  depends on both Keystone and NBTAPI, which marks a build made for Keystone 1.x; that error means a jar was missed.
- **NBTAPI is no longer required.** `plugin.yml` no longer lists it and the Dependency check no longer looks for it.
  You may remove the NBTAPI jar once every other plugin on the server is done with it.
- **gangland-api 4.0** (a major bump, see section 4).
- Bartizan: use the release made for Keystone 2 (0.7.0).

## 2. What changes for items
- Items players already own keep working: Keystone 2 still reads the old NBTAPI root tags, so every lookup by tag
  (money, loot keys, cars, jetpacks, grapples, wands, trade signs, shops) finds old and new items alike. A tag that
  Gangland writes again (fuel level, wand settings) moves to the PDC key by key.
- A car item keeps its paint, its burst and damaged tyres and its durability (`car_paint`, `car_color_name`,
  `car_tyre_multiplier`, `car_hidden_parts`, `car_durability`), also out of a chest, an ender chest or a seized inventory.
  A damaged car stays damaged: the upgrade is no free repair.
- New and re-tagged items store their tags in the PDC.
- Loot chest wands are now tagged through `ItemBuilder.addTag`, like every other Gangland item.

**Unique items.** A unique item is recognised by identity: its `uniqueItem` text names a registered unique item and
the material matches. Old and new copies are both recognised, so the join and respawn grants never hand out a second
one. `UniqueItem.TAG_NAMES` lists every tag the builder writes (`uniqueItem`, `loot_key`, `fuel`, `fuel_current`,
`fuel_max`), and only a recognised stack is converted:
- on join, the inventory and the ender chest, on the main thread, before the join items are granted;
- on a seized-inventory restore, the seized stacks and the ones gained in jail.

An old stack that is not converted yet does not stack with a new one; nothing is lost. If Keystone's self-check
reports `FAIL`, nothing converts, and every item still works.

**Seized inventories.** The restore drops a unique item gained in jail when the seized inventory holds the same
unique item (same `uniqueItem`, same material), also when the two are not `isSimilar` (an old and a new copy, such as
a phone). An item with `Allow_Duplicates: true` (in the shipped `unique_items.yml`: `gasoline`, `lockpick`,
`epic_key`, `legendary_key`) is always kept, so a second fuel can or loot key gained in jail stays with the player. A
stack whose `uniqueItem` is not a registered key (another plugin's tag, or one removed from `unique_items.yml`) is
always kept.

## 3. Before and after you upgrade
The Keystone guide (`docs/phase-h23-item-tags.md`, "Upgrade guide") is the checklist. For a Gangland server:
- **Replace everything in the same restart:** Keystone 2.0.0, Bartizan 0.7.0, Gangland 0.25.0 and every module jar.
  Do not boot in between with only some of them updated.
- **Back up** every world folder, Gangland's database (`.db` with its `-wal`/`-shm`, or a MySQL dump), Oriel's
  database, `Citizens/saves.yml`, any inventory-sync database or other MySQL store servers share, and the plugin and
  module jars.
- **Your settings are set aside, as with every new version.** On the first start `settings.yml`, the language files in
  `message/` if you have them, and the menus in `inventory/` are written fresh from the jar. Your old file stays beside each one as
  `<name>-old.yml` (or `-old (1).yml` when that name is taken). Copy your own values back into the new file; do not put
  the old file back as a whole.
- **On a network,** upgrade every server that shares a database or synchronised inventories in the same window. A
  server still on the old jars sees new items as plain items.
- **Outside tools that match root NBT** (DeluxeMenus `nbt_*` filters, `/clear` predicates, datapacks) do not see
  items created or converted by 0.25.0.
- **Rolling back by jars only is not supported.** The old version does not recognise new or converted unique items,
  so each player is given another one on join or respawn, and both copies work again after a re-upgrade. Restore the
  backups instead.

## 4. Module API 4.0
`GanglandApi.VERSION` is `"4.0"`. No type changed, but a module jar built for 3.x still expects NBTAPI. Every shipped
`module.yml` now declares `Host_Api: 4.0`, and the existing Host_Api rule refuses a stale 3.x jar with
`needs host API`. Replace every jar in `plugins/Gangland_Warfare/modules/` with its 0.25.0 build; do not mix.
