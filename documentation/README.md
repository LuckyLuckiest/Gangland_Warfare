# Gangland Warfare — Documentation

[← Back to Project](../README.md)

---

## 📚 Table of Contents

### Version Changelogs

| Version                                 | Status  | Changelog                                                      |
|-----------------------------------------|---------|----------------------------------------------------------------|
| [v0.26.0](./v0.26.0/CHANGELOG.md)       | Current | Text prompts from Keystone, AnvilGUI removed: Keystone 2.2.0 required, gangland-api 5.0, stale module jars refused |
| [v0.25.0](./v0.25.0/CHANGELOG.md)       | Previous | Item tags without NBTAPI: Keystone 2.0.0 required, gangland-api 4.0, stale module jars refused |
| [v0.24.1](./v0.24.1/CHANGELOG.md)       | Previous | Damaged cars at sell signs: `[SELL]` signs refuse a car with a flat or damaged tyre or missing durability, as car-sell signs do (needs Keystone 1.18.0, gangland-api 3.3; replace the core and every module jar together) |
| [v0.24.0](./v0.24.0/CHANGELOG.md)       | Previous | Models: drawn models from `models.yml` (police helicopters, cars with shootable tyres) and `/glw reload models`, bullets stop on car zones and helicopter hitboxes with Bartizan 0.6.3 (needs Keystone 1.18.0, gangland-api 3.2; replace Keystone, the core and every module jar together) |
| [v0.23.2](./v0.23.2/CHANGELOG.md)       | Previous | Nothing lost, every arrest counts: no free cell is a fine and a release, items are never lost or duplicated, quickstart jail setup, the cuffed countdown and Paperwork in hand, permission defaults declared (needs Keystone 1.17.0, gangland-api 3.1) |
| [v0.23.1](./v0.23.1/CHANGELOG.md)       | Previous | Police cars: cops chase drivers in cars from 2 stars, cars now move at their Max_Speed, the prisoner escort walks to the prisoner first (needs Keystone 1.17.0, gangland-api 3.1) |
| [v0.23.0](./v0.23.0/CHANGELOG.md)       | Previous | Heavy units: K9 dogs with a handler, a police chopper over the chase, mounted police on horses, horse theft and chopper crimes (needs Keystone 1.17.0, gangland-api 3.0) |
| [v0.22.0](./v0.22.0/CHANGELOG.md)       | Previous | Record, jail and the road: criminal record and Dead or Alive, wanted posters, NPC bounty hunters and licences, playable jail with quarry and commissary, prisoner transport on foot, gang heat and raids, precinct payroll, phone bounty board, friend bail, roadblocks and spike strips, pursuit breakers, temporary block restore, signs on keystone-sign (needs Keystone 1.17.0, gangland-api 3.0; replace Keystone, the core and every module jar together) |
| [v0.21.7](./v0.21.7/CHANGELOG.md)       | Previous | Turf garrison: bought guards stand on the turf while its area is loaded, guards answer cops at all times unless on Hold, three guard powerups (Guard Toughness, Bigger Guard Waves, Faster Reinforcements; copy them into turf_powerups.yml), Quartermaster panels get the border, fill and readable lore (needs Keystone 1.15.5, gangland-api 2.7) |
| [v0.21.6](./v0.21.6/CHANGELOG.md)       | Previous | Disguise difficulty: the cops remember you for 3, 5, 10 or 20 seconds by your stars and the pieces you must change grow with it, a swap in front of a cop no longer works, glass no longer hides you from a cop at the window, cops hold fire on a player they do not recognise, the cops tell you when they lose you, role cops see in the dark again at 4-5 stars (needs Keystone 1.15.5, gangland-api 2.7) |
| [v0.21.5](./v0.21.5/CHANGELOG.md)       | Previous | Disguise fix: the suspect description names every worn piece and the weapon, recognition follows live sight, the cops tell you whether they know you, Spanish chase text (needs Keystone 1.15.5, gangland-api 2.7) |
| [v0.21.4](./v0.21.4/CHANGELOG.md)       | Previous | Bounty pay-off: /glw bounty pay and the pay sign, money goes to the city, online posters told, bounty sign no longer throws (needs Keystone 1.15.5, gangland-api 2.7) |
| [v0.21.3](./v0.21.3/CHANGELOG.md)       | Previous | Playtest fixes: hostile civilians never call 911, Quartermaster returns to post and respawns, short command usage, first tab never empty (needs Keystone 1.15.5, gangland-api 2.7) |
| [v0.21.2](./v0.21.2/CHANGELOG.md)       | Previous | Who saw it: cop eyewitness reports, witness head counts, silent officers and radio check-ins, no free clear by killing every cop (needs Keystone 1.15.4, gangland-api 2.7) |
| [v0.21.0](./v0.21.0/CHANGELOG.md)       | Released | How it ends: surrender, busted, lockpicks, rescues, crew heat, pursuit report, standoffs, breaches, clean getaway and the city's Most Wanted (needs Keystone 1.15.3, gangland-api 2.7) |
| [v0.20.0](./v0.20.0/CHANGELOG.md)       | Released | Street crime: witnesses and 911, disguises, patrols and pull-overs, tracker tags, scanner and map, overwatch, store hold-ups, hot-cash bag, fence and crew lookout |
| [v0.19.0](./v0.19.0/CHANGELOG.md)       | Stable  | Gang & Turf III: player-placed Quartermaster, guard orders Defend/Hold, owner alerts for attacks, deaths and arrests |
| [v0.18.0](./v0.18.0/CHANGELOG.md)       | Stable  | Gang & Turf II: gang fights in arenas (new module), gang levels with fees, friendly-fire rules, safehouses, rally, guard waves, gang chat and stats (needs Keystone 1.15.3, Host_Api 2.6) |
| [v0.17.1](./v0.17.1/CHANGELOG.md)       | Stable  | Permission patch: non-op gang owners can disband; rename, ally, bank, wanted, car, jetpack and other player verbs default to true (needs Keystone 1.15.3) |
| [v0.17.0](./v0.17.0/CHANGELOG.md)       | Stable | Gang & Turf I: turf map and HUD, owners-online capture window, one capture bar, alerts anywhere, income rules and gang levels, Quartermaster prices, gang bounty, gang chat and recruiting (needs Keystone 1.15.3; 1.15.3 also flushes the database journal on a clean stop, so a stopped server's .db file is complete) |
| [v0.16.1](./v0.16.1/CHANGELOG.md)       | Stable  | Cops N Crooks patch: post-escape search and bounty bar, turf defenders answer cops, command and radio text, tab completion (needs Keystone 1.15.1) |
| [v0.16.0](./v0.16.0/CHANGELOG.md)       | Stable  | Cops N Crooks "Where they come from": dispatch from stations, mixed-tier squads, perimeter posts, hideouts, cold trail, hospital respawns, bribe-star pickups |
| [v0.15.2](./v0.15.2/CHANGELOG.md)       | Stable  | Cops N Crooks "Smart star drops": AUTO mode judges chase endings, learning per player and level, momentum timers |
| [v0.15.0](./v0.15.0/CHANGELOG.md)       | Stable  | Cops N Crooks "Lose them": heat, evasion, wanted HUD, charge sheet, regroup, paid bounties |
| [v0.7.5-DEV](./v0.7.5-DEV/CHANGELOG.md) | Stable | Traders, Banker NPC, Bail — **Cops N Crooks feature-complete** |
| [v0.7.4-DEV](./v0.7.4-DEV/CHANGELOG.md) | Stable  | Civilians, five weapon categories, gadgets (cars + jetpacks)   |
| [v0.7.3-DEV](./v0.7.3-DEV/CHANGELOG.md) | Stable  | Cops N Crooks, Wearables                                       |

---

### Core Feature Guides

Guides for features that are part of the base plugin and not tied to a specific version.

| #  | Guide                                              | Summary                                                          |
|----|----------------------------------------------------|------------------------------------------------------------------|
| 1  | [Gangs](./features/gangs.md)                       | Creating gangs, member management, alliances, and gang bank      |
| 2  | [Economy](./features/economy.md)                   | Personal balance, bank accounts, death penalties, admin commands |
| 3  | [Waypoints](./features/waypoints.md)               | Teleportation destinations, costs, timers, and safe zones        |
| 4  | [Loot Chests](./features/loot_chests.md)           | Randomized reward containers, tiers, and keys                    |
| 5  | [Levels](./features/levels.md)                     | XP system, level formulas, and skill upgrades                    |
| 6  | [Unique Items](./features/unique-items.md)         | Phone, lockpicks, keys, and custom inventory behavior            |
| 7  | [Scoreboard](./features/scoreboard.md)             | Moved to the standalone Plaque plugin as of 0.10.0                |
| 8  | [Wanted & Bounty](./features/wanted-bounty.md)     | Wanted stars, cop scaling, and bounty system                     |
| 9  | [Trade Signs](./features/trade-signs.md)           | In-world generic `item-buy`/`item-sell` signs (any item definition, not just weapons) |
| 10 | [Ranks](./features/ranks.md)                       | Gang rank hierarchy and permission management                    |
| 11 | [Database & Setup](./features/database.md)         | MySQL/SQLite config, auto-save, and first-time setup             |
| 12 | [Inventory System](./features/inventory.md)        | Custom GUI menus, slots, conditions, pagination, and API usage   |
| 13 | [Cops N Crooks](./features/cops-n-crooks.md)       | Police NPC AI, spawning, pursuit, and arrest                     |
| 14 | [Traders](./features/traders.md)                   | Trader NPCs — buy, barter, sell, tip; mood and traits (module: `gangland-npc-shops`) |
| 15 | [Bank & Banker](./features/bank.md)                | Banker NPC, tier ladder, daily caps, interest, loans (module: `gangland-npc-shops`) |
| 16 | [Jail & Detainment](./features/jail-detainment.md) | Handcuffing, jailing, bail, bribery, and sentence timers         |
| 17 | [Turf](./features/turf.md)                         | Turf capture, the `/glw map` grid, HUD line, placeholders and turf admin (module: `gangland-turf`) |
| 18 | [Models](./features/models.md)                     | `models.yml`, the helicopter and sports car models, shootable tyres |

Weapons, ammunition and wearables are provided by the standalone **Bartizan** plugin as of 0.9.0, not this repo —
see its own documentation in `E:\Programming\java\Bartizan\documentation`.

---

### Developer Documentation (Codebase Internals)

In-depth technical documentation for developers working on the codebase.

| #  | Guide                                                       | Summary                                                      |
|----|-------------------------------------------------------------|--------------------------------------------------------------|
| 1  | [Architecture Overview](./developer/architecture.md)        | Plugin lifecycle, initialization, event system, module graph |
| 2  | [Module Reference](./developer/modules.md)                  | Every module with classes, purpose, and dependencies         |
| 3  | [Dependency Injection](./developer/dependency-injection.md) | DI container, autowiring, listener discovery                 |
| 4  | [Persistence Layer](./developer/persistence.md)             | Repository pattern, database, tables, auto-save              |
| 5  | [Command System](./developer/commands.md)                   | Argument tree, dispatch, tab completion, adding commands     |
| 6  | [Cops N Crooks](./developer/cops-n-crooks.md)               | Cop NPC AI, spawning, wanted system, bounty tracking (module: `cops-n-crooks`) |
| 7  | [Gadget System](./developer/gadgets.md)                     | Cars, jetpacks, fuel, physics (module: `gangland-gadget`)    |
| 8  | [Civilian NPCs](./developer/civilians.md)                   | Behaviors, spawning, trader interaction (module: `gangland-civilians`, split out of cops-n-crooks in 0.9.0) |
| 9  | NPC Shops                                                    | Trader and banker NPC shops (module: `gangland-npc-shops`, split out of cops-n-crooks in 0.9.0) — no dedicated developer-internals page yet; see the [Traders](./features/traders.md) and [Bank & Banker](./features/bank.md) feature guides |
| 10 | [Item System](./developer/items.md)                         | Parsing, unique items, fuel (item conversion/serialization now lives in Keystone's `keystone-item`) |
| 11 | [UI Framework](./developer/ui-framework.md)                 | Inventory, signs, loot chests, holograms                     |
| 12 | [Configuration Reference](./developer/configuration.md)     | All YAML files, settings, formulas, defaults                 |

Bartizan integration (what the core gets from the weapons plugin, and what degrades without it) is documented in
Upgrading to 0.26.0 (Keystone 2.2.0 and gangland-api 5.0; replace Keystone, the core jar and every module jar together) is in [`v0.26.0/CHANGELOG.md`](./v0.26.0/CHANGELOG.md).
Upgrading to 0.25.0 (NBTAPI no longer needed, Keystone 2.0.0, gangland-api 4.0) is in [`migration-0.25.0.md`](./migration-0.25.0.md).
Upgrading to 0.24.0 (drawn models, cars with shootable tyres, garages; Keystone 1.18.0, Bartizan 0.6.3 and gangland-api 3.2; replace Keystone, Bartizan, the core jar and every module jar together) is in [`migration-0.24.0.md`](./migration-0.24.0.md).

Upgrading to 0.23.2 (no free cell is a fine and a release, permission defaults for the phone, bounties and the bypasses; Keystone 1.17.0 and gangland-api 3.1 are unchanged from 0.23.1; replace the core jar and every module jar together) is in [`migration-0.23.2.md`](./migration-0.23.2.md).
Upgrading to 0.23.1 (police cars and cars at their real `Max_Speed`; gangland-api 3.1, Keystone 1.17.0 unchanged; replace the core jar and every module jar together) is in [`migration-0.23.1.md`](./migration-0.23.1.md).
Upgrading to 0.23.0 (K9 dogs, the police chopper and mounted police; Keystone 1.17.0 and gangland-api 3.0 are unchanged from 0.22.0) is in [`migration-0.23.0.md`](./migration-0.23.0.md).
Upgrading to 0.22.0 (replace Keystone 1.17.0, the core jar and every module jar together) is in [`migration-0.22.0.md`](./migration-0.22.0.md).
[`bartizan-integration.md`](./bartizan-integration.md); server-owner migration notes are in
[`migration-0.9.0.md`](./migration-0.9.0.md), [`migration-0.15.0.md`](./migration-0.15.0.md) (upgrading from 0.13.0 to 0.15.0, the Cops N Crooks chase), [`migration-0.15.1.md`](./migration-0.15.1.md) (module-owned settings), [`migration-0.16.0.md`](./migration-0.16.0.md) (0.16.0 dispatch, stations, posts, and hideouts), and [`migration-0.16.1.md`](./migration-0.16.1.md) (0.16.1 Keystone 1.15.1, moved text keys, new keys), [`migration-0.17.0.md`](./migration-0.17.0.md) (0.16.1 to 0.17.0, Gang & Turf I), [`migration-0.18.0.md`](./migration-0.18.0.md) (0.17.0 to 0.18.0, Gang & Turf II), [`migration-0.19.0.md`](./migration-0.19.0.md) (Gang & Turf III: owner Quartermaster placement, hub rows, gang tag, owner-naming refusal, ally permissions), and [`migration-0.20.0.md`](./migration-0.20.0.md) (Street crime, both waves: Host_Api 2.7 modules, Bartizan 0.6.0, the hot-cash bag, new keys with defaults), and [`migration-0.21.0.md`](./migration-0.21.0.md) (0.20.0 to 0.21.0, How it ends: arrests, crew heat, pursuit report, getaway XP, Most Wanted), and [`migration-0.21.1.md`](./migration-0.21.1.md) (0.21.0 to 0.21.1, brandish warning: star at once, short crime subtitle), and [`migration-0.21.2.md`](./migration-0.21.2.md) (0.21.1 to 0.21.2, witness-based wanted: one crime per cop kill, no free clear after a wipe), and [`migration-0.21.3.md`](./migration-0.21.3.md) (0.21.2 to 0.21.3, playtest fixes: Quartermaster wander and respawn, short command usage, Keystone 1.15.5), and [`migration-0.21.4.md`](./migration-0.21.4.md) (0.21.3 to 0.21.4, bounty pay-off: /glw bounty pay, the pay sign, money goes to the city), and [`migration-0.21.5.md`](./migration-0.21.5.md) (0.21.4 to 0.21.5, disguise fix: Changes_Needed replaces Match_Needed, Spanish radio line), and [`migration-0.21.6.md`](./migration-0.21.6.md) (0.21.5 to 0.21.6, disguise difficulty: `By_Difficulty`, `Disguise.Lost`, no edit needed), and [`migration-0.21.7.md`](./migration-0.21.7.md) (0.21.5 or 0.21.6 to 0.21.7, turf garrison: standing guards, three guard powerups to copy into `turf_powerups.yml`). Recoil is documented in
[Version Compatibility](./developer/compatibility.md), now a Bartizan-side reflective packet call rather than an
NMS adapter this repo ships.

[Full Developer Docs Index](./developer/README.md)

---

### Quick Reference

| Topic                          | Location                                                                                        |
|--------------------------------|-------------------------------------------------------------------------------------------------|
| First-time server setup        | [Database & Setup → Setup Checklist](./features/database.md#first-time-setup-checklist)         |
| Required dependencies          | [v0.7.3-DEV Changelog → New Requirements](./v0.7.3-DEV/CHANGELOG.md#new-requirements)           |
| Cop configuration (`cops.yml`) | [Cops N Crooks → Configuration](./features/cops-n-crooks.md#configuration)                      |
| Trade sign setup               | [Trade Signs → Setting Up a Sign](./features/trade-signs.md#setting-up-a-sign)                  |
| Loot chest tiers               | [Loot Chests → Chest Tiers & Unlock Items](./features/loot_chests.md#chest-tiers--unlock-items) |
| Trader traits                  | [Traders → Traits](./features/traders.md#traits)                                                |
| Bank tier ladder               | [Bank & Banker → Tier Ladder](./features/bank.md#tier-ladder)                                   |
| Bail costs                     | [Jail & Detainment → Bail](./features/jail-detainment.md#bail)                                  |
| Economy admin commands         | [Economy → Admin Commands](./features/economy.md#admin-economy-commands)                        |

---

*All commands use the `/glw` dispatcher (alias: `/gangland`).*
