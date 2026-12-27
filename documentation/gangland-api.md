# `gangland-api` — the module API and the `GanglandApi` facade

[← Back to Documentation Index](./README.md)

`gangland-api` is the only host artifact a runtime module compiles against (`provided` scope; see the root
`CLAUDE.md`'s "Module API contract" section for the contract rule and versioning). Since WS6 G1 (0.10.0) it also
publishes `GanglandApi` — a Bukkit `ServicesManager` facade an **external plugin** (not a runtime module) resolves
to reach four always-present pieces of Gangland state, modelled directly on Bartizan's own `BartizanApi`.

## Resolving the facade

```java
RegisteredServiceProvider<GanglandApi> rsp = Bukkit.getServicesManager()
        .getRegistration(GanglandApi.class);
GanglandApi api = rsp != null ? rsp.getProvider() : null;

if (api == null) {
    // Gangland is absent, disabled, or hasn't finished enabling yet
    return;
}
```

**Resolve fresh on every call — never cache the reference.** Gangland may disable, reload, or not be installed at
all; a cached reference outlives the registration it came from. This is the same rule Bartizan's own facade
documents for `BartizanApi`.

A **runtime module** never resolves the facade this way — modules already have constructor injection from the
shared `DependencyContainer` (see `documentation/module-loader.md`). `GanglandApi` is exclusively the
external-plugin surface; there is no concrete external consumer of it today (the same honest starting point
Bartizan's own facade had when it shipped).

## The four accessors (final ruling R7, `plans/WS6-api.md` §0c)

| Accessor | Returns | Always present? |
|---|---|---|
| `users()` | `UserLookupContract` | Yes — core-mandatory |
| `gangs()` | `GangMembership` (`org.luckyraven.gangland.data.gang`) | Yes — **never `null`**. Inert (every query answers its documented absent-default: `gangIdOf` → `-1`, `gangsAllied`/`alliedOrSame` → `false`, `nameOf` → empty) until the `gangland-gang` module's `GangMembershipInstaller` calls `install(...)`. Check `isInstalled()` to distinguish "module absent" from "module answered no" |
| `waypoints()` | `WaypointLookupContract` | Yes — core-mandatory |
| `bankTiers()` | `BankTiers` | Yes — already the "optional module" pattern: `tierFor(...)` returns `null` until cops-n-crooks installs a lookup |

There is **no `ranks()` accessor**. `GangLookupContract`/`RankLookupContract` live inside the `gangland-gang`
module (WS5), not in `gangland-api` — the api can never name a module type, so the facade cannot expose them.
Earlier drafts of this plan proposed a fifth accessor returning `Optional<GangLookupContract>`/
`Optional<RankLookupContract>`, resolved lazily from the `DependencyContainer`; R7 replaced that design entirely
with the `GangMembership` holder above, which needed no `Optional` and no container lookup because it is always
a core bean.

## Service table

Every `ServicesManager` registration this reactor touches, publisher and consumer, as of this gate:

| Service class | Registered by | Priority | Consumed by |
|---|---|---|---|
| `org.luckyraven.gangland.GanglandApi` | **Gangland**, `WiringConfig.ganglandApi(...)` (WS6 G1) | Normal | any external plugin (no named consumer today) |
| `org.luckyraven.keystone.placeholder.PlaceholderProvider` | **Gangland**, `WiringConfig.ganglandPlaceholder(...)` (WS1 D5) — `GanglandPlaceholder.asProvider()` | Normal | `<ScoreboardPlugin>`'s `PapiText` (Plaque), when PAPI itself is absent/has no answer |
| `org.luckyraven.keystone.item.spi.ItemVocabulary` | Bartizan (or any item-owning plugin) | Normal | **Gangland core *consumes*, does not publish** — `GanglandContext.installItemVocabularies()` folds every registration in once, after all CONFIG beans exist but before any `@PostConstruct` |
| `org.luckyraven.bartizan.api.BartizanApi` | Bartizan | Normal | Gangland's civilians/cops-n-crooks/gadget modules |
| `org.luckyraven.bartizan.api.raytrace.WeaponRaytracer` | Bartizan | Normal | Bartizan's own controllers; open to third parties |
| `org.luckyraven.bartizan.api.combat.CombatEligibility` | the consumer registers it (Gangland could, doesn't today) | Normal | Bartizan's weapon/reload controllers |

**Not services — container beans instead:**

- `ShopAdminOpener` (`gangland-api`, WS4) — a one-method interface, registered under its interface type via a
  plain `@Bean`/`DependencyContainer` entry, pulled by `TraderModuleConfig.shopViewOpener()`. Never touches
  `ServicesManager`.
- `GangMembership` (`gangland-api`, WS5 R9) — the core-owned holder documented above, installed by the gang
  module's `@PostConstruct`. Also never touches `ServicesManager`.
- `PlaceholderContribution` (`gangland-api/.../data/placeholder/extension`, WS5) and `GangItemSourceContribution`
  (`gangland-api/.../data/gang`, WS5) — library seam interfaces consumed through
  `container.getAllInstances(...)` (the "Contributions" shape, `documentation/module-loader.md`'s Core seams
  section), not facade accessors either.

## Events

`gangland-api`'s `events/` package held exactly three files, across two subpackages, until 0.15.0 added the crime and evasion events (see [Api 2.1](#api-21-0150) below):

| Event | Package | Cancellable | Public api? |
|---|---|---|---|
| `TeleportEvent` | `events.teleportation` | Yes | Yes |
| `UserLevelUpEvent` | `events.user` | Yes | Yes |
| `UserDataInitEvent` | `events.user` | Yes | **No** — physically colocated (it needs `User`, a `gangland-core` type already re-exported here) but not a designed public extension point; it fires around `PlayerBootstrapService`'s internal init timing, an implementation detail, not a stable contract |

**Future-event rule** (unchanged from the plan's original G2 decision): cancellable if fired before the action
completes (`TeleportEvent`, `UserLevelUpEvent` both `implements Cancellable`), not cancellable if fired after (a
notification) — mirrors Bartizan's `WeaponStatusApplyEvent`(cancellable)/`WeaponStatusExpireEvent`(not) split.

No other event lives in `gangland-api`. Every other `*Event` class in the reactor stays with its owning
module/core package and is reachable transitively (`gangland-core`'s general-purpose events — `LevelUpEvent`,
`BountyEvent`, `WantedEvent` family — through `gangland-api`'s existing compile-scope dependency on
`gangland-core`) rather than being promoted into `gangland-api` itself:

- `GangBountyEvent`/`GangLevelUpEvent` moved into the `gangland-gang` module (WS5) alongside the rest of
  `gang.*` — reachable by a module through `Depends: [gang]`, not through this api.
- Loot-chest's 9 events, npc-shops' trader events, turf's 7 capture/enter events, cops-n-crooks' 4 events,
  civilians' 1 event and gangland-item's `PlayerItemInitEvent` all stay module/infra-owned — no named consumer
  outside their own module, so none were promoted (WS3's explicit decline for the loot-chest 9 still stands).

## Api 5.0 (0.26.0)

`GanglandApi.VERSION` is `"5.0"`. A major bump: the host no longer carries the AnvilGUI classes, so a module built for 4.x would fail at its first prompt and is refused with `module.host.incompatible`. All ten shipped modules declare `Host_Api: 5.0`. Replace every jar in `plugins/Gangland_Warfare/modules/` together with the core jar, and Keystone with 2.1.0 or newer.

| Addition | Where | Kind |
|---|---|---|
| `TextPrompts` bean | `org.luckyraven.keystone.inventory.prompt` (Keystone 2.1.0), provided by gangland-impl `GameplayConfig` | Container bean: asks a player for one line, in an anvil window or in chat. Refuses an answer of more than 255 characters. Inject it as a `@Bean` parameter. |
| `Settings.getTextPromptMode()` | `file.configuration` | `Text_Prompt.Mode` of `settings.yml`. |
| `Messages.PROMPT_*` | `file.configuration` | The six `Information.Prompt` messages. |

## Api 4.0 (0.25.0)

`GanglandApi.VERSION` is `"4.0"`. A major bump with no type change: item tags moved from the NBTAPI plugin to the item's persistent data container (Keystone 2.0.0). A module jar built for 3.x still expects NBTAPI, so a 4.0 host refuses it with `module.host.incompatible`. All ten shipped modules declare `Host_Api: 4.0`. Replace every jar in `plugins/Gangland_Warfare/modules/` together with the core jar.

## Api 3.3 (0.24.1)

`GanglandApi.VERSION` is `"3.3"`. Additive only: nothing in 3.2 changed.

- `sign.extension.SignSaleCheck`: `refusal(ItemStack)` returns what the player is told when the core's `sell` and `item-sell` signs must not buy that stack, or `null`. Register it as a bean; the first check that objects wins.
- `BaseTradeSign.takeItem(...)` builds the item half of a sell sign with such a check, for a module's own sell sign.

The gadget module uses both and declares `Host_Api: 3.3`. Every other module keeps its `Host_Api`.

## Api 3.2 (0.24.0)

`GanglandApi.VERSION` is `"3.2"`. Additive only: nothing in 3.1 changed. The host now provides a `ModelService` bean (Keystone 1.18.0 `keystone-model`, built in `ModelConfig`), and the gadget and cops-n-crooks modules inject it, so they declare `Host_Api: 3.2`. A 3.2 module is refused by a 0.23.x host (api 3.1) with `module.host.incompatible` instead of failing the whole boot on a missing bean. The other modules keep `Host_Api: 3.0` and load on a 3.2 host.

| Addition | Where | Kind |
|---|---|---|
| `ModelService` bean | `org.luckyraven.keystone.model` (Keystone), provided by gangland-impl `ModelConfig` | Container bean: one per plugin, fed by `models.yml`. Inject it as a `@Bean` parameter. |
| `NpcCars.factsOf(Entity)` | `org.luckyraven.gangland.vehicle` | Read-only lookup, `Optional<CarFacts>`: what a gadget car is, driven or parked. Empty for any other entity. |
| `NpcCars.putOut(Player)` | `org.luckyraven.gangland.vehicle` | Puts the player who drives a gadget car out of it, without his consent. The car stays parked as after his own exit, `CarExitEvent` is called, and he stands beside the car when it returns, so he can be teleported at once. `false` when he drives none, or when another plugin refused the exit (the car is parked all the same). |
| `CarFacts` | `org.luckyraven.gangland.vehicle` | Record: `typeId` (the key in `cars.yml`), `displayName` without color codes, `colorName` (`Color_Name`, empty when the type has none). |
| `GanglandNpcMetadata.MECHANIC_ID` | `org.luckyraven.gangland.npc` | Constant `"gangland.mechanic.id"`: the Citizens metadata key on a garage mechanic, the id of his garage. A module that takes protection off NPCs must leave one with this key alone, as it does for Keystone's `NpcMetadata.TRADER_ID` and `BANKER_ID`. |

## Api 3.1 (0.23.1)

`GanglandApi.VERSION` is `"3.1"`. Additive only: nothing in 3.0 changed. The gadget and cops-n-crooks modules declare `Host_Api: 3.1`; a 3.0 module still loads on a 3.1 host, but a 3.1 module is refused by a 3.0 host with `module.host.incompatible`.

| Addition | Where | Kind |
|---|---|---|
| `NpcCars` | `org.luckyraven.gangland.vehicle` | Interface: `spawn`, `seat`, `steer`, `park`, `remove`. Offered by the gadget module's `npcCars` bean. Resolve per call with `container.getAllInstances(NpcCars.class)`; none means no NPC cars. Cars it makes are never saved and are gone after a restart. |

## Api 3.0 (0.22.0)

`GanglandApi.VERSION` is `"3.0"`. A major bump: the sign framework left `gangland-api` for Keystone. Removed: the 31 `sign-api` types, `sign.type.Sign` and `WeaponParsedSign`. Kept: the FQN list of sign types that remain in the api. `SignTypeContribution` now returns Keystone's `Sign`. Modules declare `Host_Api: 3.0`; a `2.x` module is refused with `module.host.incompatible`.

Added on 3.0 for the wanted poster sign (0.22.0, additive, `VERSION` unchanged):

| Addition | Where | Kind |
|---|---|---|
| `Messages.SIGN_POSTER_TITLE` | `org.luckyraven.gangland.file.configuration` | `Signs.Poster.Title`. Title of the wanted-poster board. |
| `Messages.SIGN_POSTER_OPENED` | same | `Signs.Poster.Opened`. Chat line after the poster board opens. |
| `Messages.SIGN_BOUNTY_VIEW_OPENED` | same | `Signs.Bounty.View_Opened`. Chat line after the bounty view opens. |
| `Settings.getBountyPosterMinimum()` | same | `Bounty.Poster.Minimum` (`settings.yml`, default `1000`). Heat a face needs to appear on a poster. |

Added on 3.0 for the 0.22.0 features (additive, `VERSION` unchanged):

| Addition | Where | Kind |
|---|---|---|
| `CarSpikedEvent` | `org.luckyraven.gangland.events.vehicle` | Fired once per spike strip a car crosses: driver `Player`, vehicle `Entity`, `Location`, `double speedMultiplier`, `int durabilityCost`. Not cancellable. |
| `Crimes.JAILBREAK` | `org.luckyraven.gangland.crime.Crimes` | `"Jailbreak"`. Committed when a jailed player breaks out through a cell-block wall. |
| `WantedCause.RECOGNIZED`, `WantedCause.RAID` | `org.luckyraven.gangland.core.wanted.WantedCause` (re-exported by the api) | Wanted causes for record recognition and gang raids. |

## Api 2.7 (0.20.0)

`GanglandApi.VERSION` is `"2.7"`. Additive only: nothing was removed, renamed or re-signed. Modules that use the new
members declare `Host_Api: 2.7` (cops-n-crooks, gangland-gadget, gangland-npc-shops, gangland-lootchest); a `2.7` module
does not load on a 0.19.x core (`module.host.incompatible`).

Added in 2.7:

| Addition | Package | Kind |
|---|---|---|
| `CarEnterEvent` | `org.luckyraven.gangland.events.vehicle` | Bukkit event, synchronous, not cancellable. `getPlayer()`, `getVehicle()`, `getCarType()`. Fired by gangland-gadget when a player enters a gadget car. |
| `CarExitEvent` | same | Bukkit event, synchronous, not cancellable. `getPlayer()`, `getVehicle()`, `isParked()`. Fired by gangland-gadget when a player leaves a gadget car. |
| `CarMoveEvent` | same | Bukkit event, synchronous, not cancellable. `getDriver()`, `getVehicle()`, `getFrom()`, `getTo()`, `getBlocksPerSecond()`. Fired by gangland-gadget, throttled. Both locations are defensively cloned in the constructor. |
| `CarDamageEvent` | same | Bukkit event, synchronous, `Cancellable`. `getVehicle()`, `getDamager()` (nullable), `getDamage()`. Fired by gangland-gadget when a gadget car takes a punch, a melee swing or environmental damage (not bullets or weapon explosions); cancelling it stops that damage. |
| `CarTheftAttemptEvent` | same | Bukkit event, synchronous, `Cancellable`. `getThief()`, `getVehicle()`, `getOwner()` (nullable UUID). Fired by gangland-gadget when a player tries to hotwire a gadget car; cancelling it stops the hotwire. |
| `Crimes.BRANDISH_NEAR_COP`, `CAR_THEFT`, `SAFE_CRACKING`, `STORE_ROBBERY`, `TRESPASS_RESTRICTED`, `EVADING_POLICE` | `org.luckyraven.gangland.crime` | Crime id constants (`"Brandish_Near_Cop"`, `"Car_Theft"`, `"Safe_Cracking"`, `"Store_Robbery"`, `"Trespass_Restricted"`, `"Evading_Police"`). They match the heat weight keys. Ids are plain strings, so a new crime needs no api bump. |
| `RadioVoice.overhears(Player listener, NpcSquad squad)` | `org.luckyraven.gangland.npc.radio` | Default method returning `false`, so today's behaviour is unchanged. A voice that returns `true` for a listener gets that squad's lines from any distance. The voice owns its own range and item checks. The squad and player gaps still apply. |

The vehicle events are the one exception to the [Events](#events) rule above: they are promoted into `gangland-api` so
modules other than gangland-gadget can listen to them without depending on it.

`SquadRadio` change: a hearer is delivered a line when the existing range terms hold or `voice.overhears(player, squad)`
is `true`. NPC hearers are still skipped, and the player-gap throttle still applies to overheard lines.

### 0.21.4 (additive, VERSION unchanged)

Bounty pay-off adds to the `2.7` line; nothing was removed or re-signed, and no module changed its `Host_Api`.
`Messages` constants are read only by `gangland-impl`.

| Addition | Where | Kind |
|---|---|---|
| `Messages.BOUNTY_PAID` | `org.luckyraven.gangland.file.configuration` | `Commands.Bounty.Paid` (COMMAND). The payer's pay-off line. |
| `Messages.BOUNTY_PAID_NOTICE` | same | `Commands.Bounty.Paid_Notice` (COMMAND). The notice to an online poster. |
| `Messages.NO_BOUNTY_SELF` | same | `Errors.Bounty.No_Bounty_Self` (ERROR). Pay-off with no bounty. |
| `Messages.BOUNTY_PAY_NO_MONEY` | same | `Errors.Bounty.Pay_No_Money` (ERROR). Pay-off with too little money. |
| `Bounty.stakes()` | `org.luckyraven.gangland.core.bounty` | Returns an unmodifiable copy of the PAID ledger keyed by poster id (a UUID string, `console`, a sender name or `legacy`). Take it before `resetBounty()` clears the ledger. |

### Api 2.7 wave 2 (0.20.0, additive, VERSION unchanged)

Wave 2 adds to the same `2.7` line; nothing was removed or re-signed, and no module changed its `Host_Api` for it.

| Addition | Package | Kind |
|---|---|---|
| `HotCash` | `org.luckyraven.gangland.data.economy` | Interface a module implements to take cash a wanted player would receive. `Take take(Player, BigDecimal, String source)` returns `WALLET`, `BAGGED` or `FULL`; `boolean fence(Player)` turns the hot cash into wallet cash. `@since 2.7`. |
| `HotCashRouter` | same | Always-present holder bean. `install(@Nullable HotCash)` sets the implementation; `isInstalled()`, `take(...)` and `fence(...)` delegate to it and fall back to the wallet when nothing is installed. `@since 2.7`. |
| `RadioVoice.relaysTo(Player hearer, NpcSquad squad)` | `org.luckyraven.gangland.npc.radio` | Default method returning `false`. A voice returns `true` to pass a line a hearer just got on to the player the squad hunts (a lookout). Sent once per line, only to a hunted player who did not hear it directly. `@since 2.7`. |
| `MoneyDepositService.depositPickup(Player, double, String variationId)` | `org.luckyraven.gangland.item.money` (gangland-item, re-exported) | Default method. Routes a money pickup through the `HotCashRouter` when one is installed; the default is the wallet deposit. |

`SquadRadio` change: after the hearer loop, a delivered hearer for whom `relaysTo` returns `true` gives the hunted player one
`Lookout_Format` line, unless the hunted player already heard the line in the loop. A line is never relayed twice.

## Api 2.4 (0.17.0)

`GanglandApi.VERSION` is `"2.4"`. Nothing was removed or changed; every row is an addition.

| Addition | Package | Kind |
|---|---|---|
| `Messages.USER_DATA_LOAD_FAILED` | `org.luckyraven.gangland.file.configuration` | Message constant (`Errors.User.Data_Load_Failed`, the kick text when a player's data cannot load) |
| `UserManager.loadStored(User)` | `org.luckyraven.gangland.core.user` | Returns `boolean`: loads only `user`'s own stored row into `user` and never caches it (the caller adds the user on success). `true` when the read succeeds, including when no row exists (the initial balance is stamped); `false` when no loader is set or the read failed, leaving the user at defaults |
| `UserManager.setStoredLoader(Predicate<User>)` | same | Installs the host loader that `loadStored` delegates to |
| `UserManager.pruneIdle(long maxIdleMillis)` | same | Returns `int`: drops offline entries idle longer than the limit, keeping load-pending ones; the autosave calls it |
| `Settings.getOfflineCacheMinutes()` | `org.luckyraven.gangland.file.configuration` | `Database.Auto_Save.Offline_Cache_Minutes` (default 30, minimum 1): the idle window `pruneIdle` uses |

`gang` and `mail` declare `Host_Api: 2.4` because they call `loadStored`. The other modules keep their `2.0`, `2.2` or
`2.3` line and still load unchanged (same major, module minor `<=` host minor). A `2.4` module does not load on a 0.16.x
core (`module.host.incompatible`).

## Api 2.6 (0.18.0)

`GanglandApi.VERSION` is `"2.6"`. Within the major, the contract is unchanged: only additions. Version `2.4` is the 0.17.0 hardening (previous section); `2.5` is reserved for another release and not used on the Gang & Turf II branch. A module built against `2.6` needs a host at
`2.6` or newer.

Added in 2.6, all additive:

| Type | Package | Purpose |
|---|---|---|
| `NpcRole` (record) | `org.luckyraven.gangland.npc` | A squad job for an NPC: 15 fields, `NONE`, `MIN_BAND_WIDTH`, `rangedBand(Double)`, `blocks(double)`. Turf guards take their roles from `Garrison.Composition`; civilian types opt in with `AI.Combat.Roles`. |
| `GangMembershipView` defaults | `org.luckyraven.gangland.data.gang` | Default methods, so an implementer overrides only what it needs. |
| `GangMembership.pvpBlocked(UUID, UUID, Location)` | `org.luckyraven.gangland.data.gang` | Friendly-fire query at a location. Answered by the real friendly-fire policy once the gang module is installed. |
| `GangChatChannel` | `org.luckyraven.gangland.data.gang` | Chat channel identifier for the gang chat API. |
| `events.gangs` | `org.luckyraven.gangland.events.gangs` | Gang events (for example `GangChatEvent`, `GangFightEndedEvent`) that a listener may observe. |
| `PlaceholderContribution.resolveGlobal` | `org.luckyraven.gangland.data.placeholder.extension` | A placeholder answered without a player. |
| `GanglandMoneyDropClassifier.installFirst(NpcMoneyDropSource)` | `org.luckyraven.gangland.data.economy` | Installs an NPC money-drop source that is consulted before the `install()` slot. The first non-null result wins. Only `gangland-turf` uses it today. |

### Module Host_Api at 2.6

| Module | Id | Host_Api |
|---|---|---|
| `gangland-gang` | `gang` | `2.6` (calls `UserManager.loadStored`, api 2.4) |
| `gangland-gang-fights` | `fights` | `2.6` (`Depends: [gang]`) |
| `gangland-turf` | `turf` | `2.6` |
| `gangland-civilians` | `civilians` | `2.6` |
| `cops-n-crooks` | `copsncrooks` | `2.6` |

The other modules keep their lines: `gangland-gadget` and `gangland-npc-shops` `2.2`; `gangland-lootchest` and
`gangland-healthbars` `2.0`; `gangland-mail` `2.4` (it calls `loadStored`). A module is accepted when its `Host_Api` has the host's major and a
minor not above the host's minor.

## Api 2.3 (0.16.0)

`GanglandApi.VERSION` is `"2.3"`. `cops-n-crooks` and `gangland-turf` declare `Host_Api: 2.3` because they publish places
through the region SPI; every other module keeps its `2.0` or `2.2` line and still loads (same major, module minor `<=`
host minor). A `2.3` module does not load on a 0.15.x core. Nothing was removed or changed; every row is an addition.
The bump is one minor for everything below (owner ruling D14, 2026-10-07).

| Addition | Package | Kind |
|---|---|---|
| `RegionShape` (sealed: `Cuboid`, `Sphere`) | `org.luckyraven.gangland.data.region` | `contains(x, y, z)` and `footprint()` (horizontal area, the "smaller wins" key). `Cuboid.of(x1, y1, z1, x2, y2, z2)` normalises two corners (inclusive block coordinates); `Cuboid.column(x1, z1, x2, z2)` is unbounded in Y (a turf column). `Sphere(x, y, z, radius)` |
| `PlaceRegion` | same | Record `(id, name, world, shape, ownerGangId, tags)`; `id` is `<source>:<local id>` (`copsncrooks:12`, `turf:3`, `waypoint:7`). Tag constants `TAG_DISTRICT`, `TAG_HIDEOUT`, `TAG_RESTRICTED`, `TAG_TURF`, `TAG_BREAKER` (`district`, `hideout`, `restricted`, `turf`, `breaker`); `NO_OWNER` is `-1`; `contains(Location)` and `hasTag(tag)` |
| `RegionProvider` | same | The SPI: `String source()` and `List<PlaceRegion> regionsAt(Location at)` (every region of that provider containing `at`; empty, never null; main thread) |
| `PlaceNames` | same | Core holder bean, inert until a provider registers. `register(provider)` (a second provider with the same `source()` replaces the first), `unregister(source)`, `regionsAt(at)` (smallest footprint first, ties in registration order; a provider that throws is skipped for that call and logged at warn), `placeAt(at)` (first region with a non-blank name), `locate(at)` (its name) and `withTag(at, tag)` (smallest region carrying the tag). Empty for a null location or world |
| `Waypoint.WaypointType.HOSPITAL` | `org.luckyraven.gangland.data.teleportation` | Enum constant (safe zone: true). The database stores the name, so no migration |
| `WantedCause.CONTACT` | `org.luckyraven.gangland.core.wanted` | Enum constant: the phone/command/sign contacts and the bribe-star pickups. Lives in `gangland-core`, re-exported by the api |
| `Settings.isSelfDefenceEnabled()`, `getSelfDefenceWindowSeconds()`, `getSelfDefenceMinDamage()`, `getSelfDefencePairCooldownSeconds()` | `org.luckyraven.gangland.file.configuration` | `Wanted.Self_Defence.Enable` / `Window_Seconds` / `Min_Damage` / `Pair_Cooldown_Seconds` |
| `Settings.getBountyTakedownMinimum()` | same | `Bounty.Takedown_Minimum` (`BigDecimal`) |
| `Settings.isContactsEnabled()`, `getContactsPricePerStar()`, `getContactsCooldownSeconds()`, `getContactsMaxStars()` | same | `Wanted.Contacts.Enable` / `Price_Per_Star` / `Cooldown_Seconds` / `Max_Stars` |
| `Settings.isHospitalEnabled()`, `getHospitalShieldSeconds()` | same | `User.Death.Hospital.Enable` and `Shield_Seconds` (5; 0 or less = no shield) |
| `Messages.CONTACT_USED`, `CONTACT_SEEN`, `CONTACT_COOLDOWN`, `CONTACT_NOT_WANTED`, `CONTACT_NO_MONEY`, `CONTACT_DISABLED`, `DEATH_WARD_BILL`, `DEATH_HOSPITAL_SHIELD` | same | The eight new message constants, paths `Wanted_Level.Contact.*`, `Death.Ward_Bill`, `Death.Hospital_Shield`, English and Spanish |
| `PlaceNames` core bean | `gangland-impl` `DataConfig.placeNames()` | The one instance a module injects |

That is 4 + 1 + 4 + 2 = eleven `Settings` getters and eight `Messages` constants. `GanglandApi` keeps its four accessors
(`users()`, `gangs()`, `waypoints()`, `bankTiers()`); `PlaceNames` is a bean, not a facade accessor.

### Publishing places from a module (RegionProvider how-to)

Implement `RegionProvider`, then register it with the `PlaceNames` bean **from a bean method** (the module's own
`@Configuration`), so no module needs a `Depends:` on another to read places:

```java
public final class TurfRegionProvider implements RegionProvider {
	private final TurfManager turfs;

	public TurfRegionProvider(TurfManager turfs) {
		this.turfs = turfs;
	}

	@Override
	public String source() {
		return "turf";                       // also the id prefix
	}

	@Override
	public List<PlaceRegion> regionsAt(Location at) {
		Turf turf = turfs.findAt(at);
		if (turf == null) return List.of();
		// ... id "turf:<id>", the display name, a Cuboid.column, the owner gang or NO_OWNER, tags {turf[, hideout]}
	}
}

@Bean
public TurfRegionProvider turfRegionProvider(TurfManager turfs, PlaceNames places) {
	TurfRegionProvider provider = new TurfRegionProvider(turfs);
	places.register(provider);
	return provider;
}
```

Rules: the `id` must be globally unique (`<source>:<local id>`); `name` is what the radio says (leave it blank for a region
that must not be spoken); tag a region `hideout` to make it a hideout for the evasion clock (owner `-1` = open to everyone,
a gang id = that gang only); keep `regionsAt` cheap (it is called on the AI tick) and free of side effects; never cache a
`PlaceNames` result. A consumer reads `placeNames.locate(location)`, `placeAt` or `withTag(location, PlaceRegion.TAG_HIDEOUT)`.
Providers shipped in 0.16.0: `copsncrooks` (admin regions placed with the setup wand), `turf` (owned turfs are hideouts of
their gang) and `waypoint` (gang waypoints are hideouts of their gang, a sphere of the waypoint's radius, 8 blocks when it is 0,
at most 64).

---

## Api 2.2 (0.15.1)

`GanglandApi.VERSION` is `"2.2"`. cops-n-crooks, gangland-civilians, gangland-turf, gangland-gang, gangland-gadget and
gangland-npc-shops declare `Host_Api: 2.2` because their settings moved out of the core `settings.yml` into their own
YAML and they read them through `MovedSetting`. Modules built for 2.0 or 2.1 still load. Nothing was removed or changed.

| Addition | Package | Kind |
|---|---|---|
| `MovedSetting` | `org.luckyraven.gangland.file.configuration` | One-release bridge. `MovedSetting.of(moduleFile, fileManager, moduleId)`, then `getInt`/`getLong`/`getDouble`/`getBoolean`/`getString`/`getStringList(path, legacyPath, def)` and `getMoney(path, legacyPath, "def")`. Returns the legacy value (with one warning) only when it is set, differs from the default and the module file still holds the default; the legacy value is `settings.yml`'s, or, when `settings.yml` does not set the path, the newest `settings-old*.yml` backup Keystone wrote on upgrade. Otherwise it returns the module value |
| `PlaceholderContribution.resolveSetting(parameter)`, `PlaceholderContributions.resolveSetting(parameter)` | `org.luckyraven.gangland.data.placeholder.extension` | `default` null. A playerless placeholder (a module-owned setting such as `gang_create_fee`); the core asks it for a null-player request before its own settings map |
| `WantedKillTracker.readsComboSettings()` | `org.luckyraven.gangland.core.wanted` | `default` false. A delegate answering true reads `Kill_Combo.Enable`/`.Reset_After` from its own config: the core routes it every counted kill and passes `0` as `resetAfterSeconds` |
| `WantedKillTrackers.routesKills()`, `recordKill(killer, wanted, victim)`, `WantedKillTrackers(BooleanSupplier, IntSupplier)` | same | The core no longer passes the combo settings from `EntityDamageListener`. The legacy suppliers feed only a pre-2.2 delegate. `routesKills(boolean)` and the four-argument `recordKill` stay, deprecated |

## Api 2.1 (0.15.0)

`GanglandApi.VERSION` is `"2.1"`. The cops-n-crooks and gangland-civilians modules declare `Host_Api: 2.1` because they
use the crime bus below; a module that only uses 2.0 types keeps `Host_Api: 2.0` and still loads (same major, module
minor `<=` host minor). Nothing was removed or changed; every row is an addition.

| Addition | Package | Kind |
|---|---|---|
| `CrimeService` | `org.luckyraven.gangland.crime` | Core bean (`WiringConfig.crimeService()`). `commit(player, crimeId, location[, seenByCop, witnesses])` fires `CrimeCommittedEvent` on the main thread and returns false when a listener cancelled it |
| `Crimes` | `org.luckyraven.gangland.crime` | String constants for the crime ids 0.15.0 publishes: `Kill_Player`, `Kill_Civilian`, `Kill_Cop`, `Assault_Cop`, `Assault_Civilian`, `Resisting_Arrest`. Crime ids are plain strings, so a new crime needs no api bump |
| `CrimeCommittedEvent` | `org.luckyraven.gangland.events.crime` | Cancellable; `getPlayer`, `getCrimeId`, `getLocation`, `isSeenByCop`, `getWitnesses` (witnesses is 0 from every 0.15.0 publisher) |
| `WantedEvasionStateEvent` | `org.luckyraven.gangland.events.wanted` | Not cancellable; `getPlayer`, `getState`, `getLevel`, `getSecondsLeft`, `getZoneCentre`, `getZoneRadius` |
| `EvasionState` | `org.luckyraven.gangland.events.wanted` | `SEEN`, `SEARCHING`, `EVADED`, `OFF` |

Also reachable by a module, because `gangland-api` re-exports `gangland-core` at compile scope (they live in core, not in
this artifact, and count as api surface under the same 2.1 bump):

| Type / member | Package | Kind |
|---|---|---|
| `WantedCause` | `org.luckyraven.gangland.core.wanted` | Enum of why a star changed (`CRIME`, `SIGN`, `ADMIN`, `RESTORE`, `DECAY`, `EVASION`, `BRIBE`, `ARREST`, `DEATH`, `UNKNOWN`) |
| `WantedStars` | same | Core bean: `raise`, `drop`, `restore`, `startDecayClock`, `installDecayPolicy`, `suppressStarChat` |
| `WantedDecayPolicy` | same | Functional seam: `handlesDecay(owner, wanted)` |
| `Wanted.setLevel(int, WantedCause)`, `incrementLevel(cause)`, `decrementLevel(cause)`, `reset(cause)` | same | The old no-cause methods stay and mean `UNKNOWN` |
| `getCause()` | `WantedLevelChangeEvent`, `WantedStartEvent`, `WantedEndEvent` | The old constructors stay and pass `UNKNOWN` |
| `MoneyFormula` | `org.luckyraven.gangland.core.money` | `evaluate(formula, variables, fallback)` never throws; `userVariables(user)` |
| `Bounty` posted/notoriety members | `org.luckyraven.gangland.core.bounty` | `getPostedAmount`, `getPostedAmountExcluding`, `getNotoriety`, `addNotoriety`, `claimPosted`, `serializeLedger`, `restoreLedger`, `restoreSaved` |
| `WantedKillTracker.exemptsKill(killer, victim)`, `appliesComboSwitch()` | `org.luckyraven.gangland.core.wanted` | `default` methods answering false. A delegate that exempts a kill (the heat tracker: defending your own turf) stops the core's kill notoriety too; one that applies `Wanted.Kill_Combo.Enable` itself gets every counted kill, while a pre-0.15.0 delegate keeps the core's combo gate |
| `Settings.isWantedTakeMoneyEnabled()`, `getWantedTakeMoneyFormula()`, `isBountyPayNotoriety()` | `org.luckyraven.gangland.file.configuration` | New `settings.yml` getters (`Wanted.Take_Money.Enable`, `.Formula`, `Bounty.Pay_Notoriety`) |
| `WantedClearContract.clearWanted(UUID, WantedCause)` | cops-n-crooks seam | A `default` method delegating to the one-argument form |

0.15.0 also fires two events that existed but were never sent: `CopDeathEvent` and `KillComboEvent` (now with a
`Kind`), both owned by cops-n-crooks, not by this api.

---

## What Gangland does not expose through the facade

- **`wanted()`/`bounty()`** — no existing lookup contract for either; nothing to wrap.
- **`placeholders()`** — `PlaceholderService` has zero external consumers; `PlaceholderProvider` (above) is
  already the public path for that need.
- **`shopRegistry()`** — WS4 explicitly recommended against it; no named consumer.
- **`modules()`/`ModuleInfo`** — cut (S1, 2026-09-14 review): `/glw module list` already exists as a command;
  nothing consumes a programmatic module listing.

## Api contract: within `2.0`, only additions

Until 0.15.0 `GanglandApi.VERSION` stayed `"2.0"` (the branch's own major bump, G0, before WS1) through every gate of this
plan. Everything WS6 G1/G2 added to the public surface, in order:

| Addition | Kind |
|---|---|
| `GanglandApi` becomes an `interface` (was `final class`) | Widening — every existing static-constant read (`VERSION`/`FULL_PREFIX`/`SHORT_PREFIX`) still compiles, confirmed reactor-wide (31 call sites, 25 files) |
| `UserLookupContract users()` | New method |
| `GangMembership gangs()` | New method |
| `WaypointLookupContract waypoints()` | New method |
| `BankTiers bankTiers()` | New method |
| `GanglandApiImpl` (`gangland-impl`) | New class, the facade's sole implementation |

No removal, rename or signature change — the contract rule (`CLAUDE.md`'s "Module API contract" section) holds.

## Follow-ups

- `japicmp` wiring — deferred until a second `2.x` release of `gangland-api` exists on a resolvable repository
  (nothing to diff against yet).
- `LocalizedModuleYaml` (WS6 G3) has one consumer (`CivilianMessages`) — `GanglandLootChestMessages`/
  `JetpackMessages` still carry their own copy of the same logic; migrating them onto the shared base is a
  follow-up, not executed by this plan.

## See also

- [`documentation/module-loader.md`](./module-loader.md) — the module-facing side (constructor injection, Core
  seams) this facade deliberately does not duplicate.
- [`documentation/migration-0.10.0.md`](./migration-0.10.0.md) — the WS6 section covering both G3 (civilians
  message migration) and G1/G2/G4 (this facade).
